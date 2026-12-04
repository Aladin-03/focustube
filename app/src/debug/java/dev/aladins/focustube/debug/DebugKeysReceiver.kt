package dev.aladins.focustube.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import dev.aladins.focustube.data.settings.AppPreferences
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Debug builds only (not in the release APK): switches the developer YouTube key on or off.
 * Removing the YouTube key in Settings switches it off so the no-key screens show; this turns it
 * back on.
 *
 *   adb shell am broadcast -n dev.aladins.focustube/.debug.DebugKeysReceiver --es devkey on
 *   adb shell am broadcast -n dev.aladins.focustube/.debug.DebugKeysReceiver --es devkey off
 */
@AndroidEntryPoint
class DebugKeysReceiver : BroadcastReceiver() {
    @Inject lateinit var preferences: AppPreferences

    override fun onReceive(context: Context, intent: Intent) {
        val state = intent.getStringExtra("devkey")
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (state) {
                    "on" -> preferences.setDevKeyOff(false)
                    "off" -> preferences.setDevKeyOff(true)
                    else -> Log.w(TAG, "Unknown devkey: $state (use on or off)")
                }
                Log.i(TAG, "Developer YouTube key: $state")
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "FocusTubeDebug"
    }
}
