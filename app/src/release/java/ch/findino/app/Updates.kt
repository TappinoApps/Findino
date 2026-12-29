package ch.findino.app

import android.widget.LinearLayout

/** The release build does not update itself: nothing here, and no code that uses the internet (see src/debug). */
@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
class Updates(screen: Screen) {
    fun onResume() {}
    fun onPause() {}
    fun onBoxClosed() {}
    fun onNewBox() {}
    fun onDestroy() {}
    fun LinearLayout.versionSection() {}
}
