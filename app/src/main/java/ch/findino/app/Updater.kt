package ch.findino.app

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/**
 * Looks on GitHub for a newer test version of the app and downloads it.
 * Each build in CI carries its run number as versionCode and publishes the APK as release "test-<number>".
 */
object Updater {
    private const val RELEASES = "https://api.github.com/repos/TappinoApps/Findino/releases?per_page=10"

    class Release(val number: Int, val tag: String, val apk: String)

    /** Checked once per app start, so the box does not come back on every return to the menu. */
    var checkedThisRun = false

    /** Only test versions update themselves; the Play Store version does not ask for the right to install apps (see src/release). */
    fun enabled(context: Context): Boolean =
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions?.contains(android.Manifest.permission.REQUEST_INSTALL_PACKAGES) == true

    fun current(context: Context): Long =
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode

    /** Calls [done] on the main thread with the newest release above the installed version, or null; [error] when GitHub cannot be reached. */
    fun check(context: Context, done: (Release?) -> Unit, error: () -> Unit = {}) {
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
            main.post { done(result?.takeIf { it.number > mine }) }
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

    /** Downloads the APK into Downloads and opens Android's installer when it is complete. */
    fun download(context: Context, release: Release) {
        val app = context.applicationContext
        val dm = app.getSystemService(DownloadManager::class.java)
        val name = "Findino-${release.tag}.apk"
        val req = DownloadManager.Request(Uri.parse(release.apk))
            .setTitle("Findino ${release.tag}")
            .setDescription("Neue Version wird geladen")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        val id = dm.enqueue(req)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                app.unregisterReceiver(this)
                val uri = dm.getUriForDownloadedFile(id) ?: return
                val install = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    app.startActivity(install)
                } catch (_: Exception) {
                }
            }
        }
        app.registerReceiver(receiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_EXPORTED)
    }
}
