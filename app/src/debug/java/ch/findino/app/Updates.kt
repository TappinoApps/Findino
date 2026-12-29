package ch.findino.app

import android.widget.LinearLayout

/**
 * The boxes about a new test version. Only debug builds contain this class and [Updater];
 * the release build has an empty one in src/release.
 */
class Updates(private val screen: Screen) {
    /** The open box is about an update (or asks for the parents on its behalf). */
    private var updateOpen = false

    /** The open box says that an update is loading. */
    private var loadingOpen = false

    /** The menu comes to the front. */
    fun onResume() {
        Updater.onChange = { offer(it) }
        offer()
    }

    fun onPause() {
        Updater.onChange = null
    }

    /** An update found while another box was open is offered now. */
    fun onBoxClosed() {
        if (Updater.onChange != null) offer()
    }

    /** A box replaces the one that is open. */
    fun onNewBox() {
        updateOpen = false
        loadingOpen = false
    }

    /** Turning the device rebuilds the screen: the update box comes back there. */
    fun onDestroy() {
        if (screen.isChangingConfigurations && screen.boxOpen && updateOpen) Updater.quiet = false
    }

    /** The section «Version» of the parents' area. */
    fun LinearLayout.versionSection() = screen.run {
        section("Version")
        val installed = "Installiert: test-${Updater.current(screen)}."
        val ver = note(when (val st = Updater.state(screen)) {
            is Updater.State.Loading -> "$installed ${st.release.tag} wird geladen (${st.percent} %)."
            is Updater.State.Ready -> "$installed ${st.release.tag} ist geladen."
            else -> installed
        })
        val upRow = Flow(screen, dp(10), center = false)
        upRow.addView(pill("Nach Update suchen") {
            val loading = Updater.state(screen) as? Updater.State.Loading
            if (loading != null) {
                ver.text = "$installed ${loading.release.tag} wird geladen (${loading.percent} %)."
                return@pill
            }
            ver.text = "$installed Suche läuft …"
            fun show(r: Updater.Release?, otherwise: String) {
                if (!ver.isAttachedToWindow) return
                val ready = (Updater.state(screen) as? Updater.State.Ready)?.release
                when {
                    ready != null && (r == null || r.number <= ready.number) -> readyBox(ready, gate = false)
                    r != null -> updateBox(r, gate = false)
                    else -> ver.text = otherwise
                }
            }
            Updater.check(screen, { show(it, "$installed Das ist die neueste Version.") },
                { show(null, "Keine Verbindung zu GitHub. Bitte später nochmals versuchen.") })
        })
        addView(upRow, lp(MATCH, WRAP).apply { topMargin = dp(10) })
    }

    /** Shows what there is to say about an update, once; [ended]: a download has just come to its end. */
    private fun offer(ended: Boolean = false) {
        if (screen.isFinishing || screen.isDestroyed) return
        val state = Updater.state(screen)
        if (ended && state is Updater.State.Ready) {
            if (updateOpen) screen.closeBox()
            if (!Updater.install(screen)) failedBox(state.release)
            return
        }
        // The download came to its end while the app was away: what comes next replaces the box that says it is loading.
        if (screen.boxOpen && loadingOpen && state !is Updater.State.Loading) {
            screen.closeBox()
            Updater.quiet = false
        }
        if (screen.boxOpen && !(ended && updateOpen)) return
        Updater.autoCheck(screen)
        if (Updater.quiet) return
        val found = Updater.found
        when (state) {
            is Updater.State.Loading -> loadingBox()
            is Updater.State.Failed -> failedBox(state.release)
            is Updater.State.Ready -> if (found != null && found.number > state.release.number) updateBox(found) else readyBox(state.release)
            Updater.State.None -> if (found != null) updateBox(found)
        }
    }

    private fun updateDialog(build: LinearLayout.() -> Unit) {
        screen.box(build)
        updateOpen = true
        Updater.quiet = true
    }

    /** Children do not install anything: asks for the parents first, unless they are already in their area. */
    private fun forParents(gate: Boolean, then: () -> Unit) {
        if (!gate) return then()
        screen.gateBox(then)
        updateOpen = true
    }

    /** A newer version is on GitHub: offers to download and install it. */
    private fun updateBox(r: Updater.Release, gate: Boolean = true) = screen.run {
        updateDialog {
            title("Neue Version")
            para("Findino ${r.tag} ist da. Du hast test-${Updater.current(screen)}.")
            buttons(
                pill("Später") { closeBox() },
                pill("Herunterladen", go = true) { forParents(gate) { startDownload(r) } },
            )
        }
    }

    private fun startDownload(r: Updater.Release) = if (Updater.download(screen, r)) loadingBox() else failedBox(r)

    private fun loadingBox() {
        screen.run {
            updateDialog {
                title("Wird geladen")
                para("Die neue Version wird heruntergeladen. Danach öffnet Android die Installation. Wenn du Findino vorher verlässt, geht es beim nächsten Öffnen weiter. Beim ersten Mal fragt Android, ob Findino Apps installieren darf: bitte erlauben.")
                buttons(pill("OK", go = true) { closeBox() })
            }
        }
        loadingOpen = true
    }

    /** The new version was downloaded while the app was not in front, or its installation was cancelled. */
    private fun readyBox(r: Updater.Release, gate: Boolean = true) = screen.run {
        updateDialog {
            Updater.offered(screen)
            title("Neue Version")
            para("Findino ${r.tag} ist geladen und kann installiert werden.")
            buttons(
                pill("Später") { closeBox() },
                pill("Jetzt installieren", go = true) {
                    forParents(gate) {
                        closeBox()
                        if (!Updater.install(screen)) failedBox(r)
                    }
                },
            )
        }
    }

    private fun failedBox(r: Updater.Release) {
        Updater.forget(screen)
        screen.run {
            updateDialog {
                title("Hat nicht geklappt")
                para("Findino ${r.tag} konnte nicht geladen werden.")
                buttons(
                    pill("Später") { closeBox() },
                    pill("Nochmals versuchen", go = true) { forParents(true) { startDownload(r) } },
                )
            }
        }
    }
}
