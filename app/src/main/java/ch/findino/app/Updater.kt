package ch.findino.app

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Looks on GitHub for a newer test version of the app and downloads it. Only debug builds do this ([enabled]).
 * Each build in CI carries its run number as versionCode and publishes the APK as release "test-<number>".
 * The download is remembered, so it can be installed later when the app was left or closed meanwhile.
 */
object Updater {
    private const val RELEASES = "https://api.github.com/repos/TappinoApps/Findino/releases?per_page=10"
    private const val APK = "application/vnd.android.package-archive"

    /** Only test versions update themselves; the Play Store version also lacks the permissions (see src/debug). */
    val enabled = BuildConfig.DEBUG

    class Release(val number: Int, val tag: String, val apk: String)

    sealed interface State {
        object None : State
        class Loading(val release: Release, val percent: Int) : State
        class Ready(val release: Release) : State
        class Failed(val release: Release) : State
    }

    /** The newest release above the installed version, once a check has found one. */
    var found: Release? = null
        private set

    /** An update box was already shown, so it does not come back on every return to the menu. */
    var quiet = false

    /** Set by the menu while it is in front; called with true when a download has ended, with false after a check. */
    var onChange: ((Boolean) -> Unit)? = null

    private var checked = false
    private var checking = false
    private var listening = false
    private var watching = false

    /** The download whose end the menu already knows, so that it is not reported twice. */
    private var reported = -1L

    fun current(context: Context): Long =
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode

    /** Checks once per app start; a check that failed (no connection) is made again the next time. */
    fun autoCheck(context: Context) {
        if (checked || checking) return
        checking = true
        tidy(context)
        check(context, { checking = false; checked = true; onChange?.invoke(false) }, { checking = false })
    }

    /** Calls [done] on the main thread with the newest release above the installed version, or null; [error] when GitHub cannot be reached. */
    fun check(context: Context, done: (Release?) -> Unit, error: () -> Unit) {
        val mine = current(context)
        val main = Handler(Looper.getMainLooper())
        Thread {
            val result = try {
                val c = URL(RELEASES).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                val body = c.inputStream.bufferedReader().use { it.readText() }
                c.disconnect()
                newest(JSONArray(body))
            } catch (_: Exception) {
                main.post(error)
                return@Thread
            }
            main.post {
                found = result?.takeIf { it.number > mine }
                done(found)
            }
        }.start()
    }

    private fun newest(list: JSONArray): Release? {
        var best: Release? = null
        for (i in 0 until list.length()) {
            val r = list.getJSONObject(i)
            if (r.optBoolean("draft")) continue
            val tag = r.optString("tag_name")
            val n = tag.removePrefix("test-").toIntOrNull() ?: continue
            val assets = r.optJSONArray("assets") ?: continue
            var url: String? = null
            for (k in 0 until assets.length()) {
                val a = assets.getJSONObject(k)
                if (a.optString("name").endsWith(".apk")) url = a.optString("browser_download_url")
            }
            if (url != null && (best == null || n > best.number)) best = Release(n, tag, url)
        }
        return best
    }

    // ---------- The download ----------

    private fun prefs(context: Context) = context.getSharedPreferences("updater", Context.MODE_PRIVATE)
    private fun manager(context: Context) = context.getSystemService(DownloadManager::class.java)
    private fun downloadId(context: Context) = prefs(context).getLong("id", -1)

    /** How far the remembered download is. */
    fun state(context: Context): State {
        val p = prefs(context)
        val id = downloadId(context)
        if (id < 0) return State.None
        val release = Release(p.getInt("number", 0), p.getString("tag", "")!!, p.getString("apk", "")!!)
        val state = if (release.number <= current(context)) State.None else query(context, id, release)
        if (state === State.None) forget(context)
        if (state is State.Loading) {
            listen(context)
            watch(context)
        }
        return state
    }

    private fun query(context: Context, id: Long, release: Release): State {
        manager(context).query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) return State.None
            fun long(column: String) = c.getLong(c.getColumnIndexOrThrow(column))
            return when (long(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val path = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI))?.let { Uri.parse(it).path }
                    if (path != null && File(path).exists()) State.Ready(release) else State.None
                }
                DownloadManager.STATUS_FAILED -> State.Failed(release)
                else -> {
                    val total = long(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    val sofar = long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    State.Loading(release, if (total > 0) (sofar * 100 / total).toInt() else 0)
                }
            }
        }
        return State.None
    }

    /** Starts the download into the app's own folder, replacing an earlier one; false when Android refuses it. */
    fun download(context: Context, release: Release): Boolean {
        forget(context)
        val id = try {
            manager(context).enqueue(DownloadManager.Request(Uri.parse(release.apk))
                .setTitle("Findino ${release.tag}")
                .setDescription("Neue Version wird geladen")
                .setMimeType(APK)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "Findino-${release.tag}.apk"))
        } catch (_: Exception) {
            return false
        }
        prefs(context).edit().putLong("id", id).putInt("number", release.number)
            .putString("tag", release.tag).putString("apk", release.apk).apply()
        listen(context)
        return true
    }

    /** Opens Android's installer with the finished download; false when that is not possible. */
    fun install(context: Context): Boolean {
        val uri = manager(context).getUriForDownloadedFile(downloadId(context)) ?: return false
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            quiet = false // Whoever cancels there gets the offer again on the return to the menu.
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Drops the remembered download together with its file. */
    fun forget(context: Context) {
        val id = downloadId(context)
        if (id >= 0) manager(context).remove(id)
        prefs(context).edit().clear().apply()
    }

    /** Deletes APKs of earlier updates; Android only lists the downloads this app has started. */
    private fun tidy(context: Context) {
        val keep = downloadId(context)
        val old = ArrayList<Long>()
        manager(context).query(DownloadManager.Query())?.use { c ->
            val column = c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
            while (c.moveToNext()) c.getLong(column).let { if (it != keep) old.add(it) }
        }
        if (old.isNotEmpty()) manager(context).remove(*old.toLongArray())
    }

    /** The menu has just offered the finished download: a late message about its end must not open the installer as well. */
    fun offered(context: Context) {
        reported = downloadId(context)
    }

    /** Android lets only the app in front open the installer: otherwise the menu offers it on the next return. */
    private fun listen(context: Context) {
        if (listening) return
        listening = true
        val app = context.applicationContext
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) == downloadId(app)) report(app)
            }
        }, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_EXPORTED)
    }

    /**
     * Looks after the download while the menu is in front: Android sends no message when it gives up
     * for lack of space, or when the download is cancelled in the notifications.
     */
    private fun watch(context: Context) {
        if (watching) return
        watching = true
        val app = context.applicationContext
        val main = Handler(Looper.getMainLooper())
        main.postDelayed(object : Runnable {
            override fun run() {
                if (onChange != null && state(app) is State.Loading) {
                    main.postDelayed(this, 2000)
                    return
                }
                watching = false
                if (onChange != null) report(app)
            }
        }, 2000)
    }

    /** Tells the menu once that the download has ended, or that it is gone. */
    private fun report(app: Context) {
        val id = downloadId(app)
        if (id >= 0 && id == reported) return
        when (state(app)) {
            is State.Ready, is State.Failed -> {
                reported = id
                quiet = false
                onChange?.invoke(true)
            }
            State.None -> onChange?.invoke(false)
            is State.Loading -> {}
        }
    }
}
