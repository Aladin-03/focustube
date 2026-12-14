package dev.aladins.focustube.debug

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity

/**
 * Debug builds only: a blank screen the on-device test runner opens for the whole run. Some phones
 * (Transsion's Usf_Hiber) freeze an app a few seconds after it stops showing a screen, which froze
 * the database and key-store tests part-way. With this screen in front the app never counts as
 * idle. It is not Hilt, so it opens before any test has set up Hilt. It logs its lifecycle so a run
 * can show it stayed open.
 */
class KeepInFrontActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(TAG, "created")
    }

    override fun onDestroy() {
        Log.i(TAG, "destroyed (finishing=$isFinishing)")
        super.onDestroy()
    }

    private companion object {
        const val TAG = "FocusTubeKeepInFront"
    }
}
