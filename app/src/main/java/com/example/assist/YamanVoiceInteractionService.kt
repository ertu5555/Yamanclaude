package com.example.assist

import android.service.voice.VoiceInteractionService
import android.util.Log
import com.example.core.YamanRuntime

private const val VIS_TAG = "YamanVoiceInteraction"

/**
 * Registers Yaman Assist as a first-class Android Default Digital Assistant
 * (Settings > Apps > Default apps > Digital assistant app).
 * Also pre-warms the persistent Home Assistant WebSocket and MGM weather cache when ready.
 */
class YamanVoiceInteractionService : VoiceInteractionService() {

    override fun onReady() {
        super.onReady()
        Log.i(VIS_TAG, "YamanVoiceInteractionService ready; warming runtime.")
        YamanRuntime.get(applicationContext)
    }
}
