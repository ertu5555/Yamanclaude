package com.example.assist

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.core.YamanRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "YamanBootReceiver"

/**
 * Restarts the always-on "Yaman" wake-word listener after the device reboots or the app
 * is updated. Without this, the foreground mic service only starts again once the user
 * manually reopens the app — which is exactly why "Yaman" stops working after a restart
 * or after the OEM battery manager kills the app while the screen is locked.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            Log.w(TAG, "Skipping wake-word restart: RECORD_AUDIO not granted")
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val config = YamanRuntime.get(appContext).settingsStore.configFlow.first()
                if (config.wakeWordEnabled) {
                    YamanWakeWordService.start(appContext)
                    Log.i(TAG, "Yaman wake-word service restarted after $action")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not restart wake-word service: ${e.message}")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
