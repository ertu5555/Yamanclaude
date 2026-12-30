package com.example.assist

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession

/**
 * Invoked immediately by the Android OS on power-button hold, corner swipe, or Bluetooth headset
 * trigger. Launches AssistActivity as a translucent frosted-glass bottom overlay right over the
 * active app without navigating away from it.
 */
class YamanVoiceSession(context: Context) : VoiceInteractionSession(context) {

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val launchIntent = Intent(context, AssistActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(AssistActivity.EXTRA_TRIGGER_SOURCE, "voice_interaction_session")
            putExtra(AssistActivity.EXTRA_WAKE_GREETING, true)
        }
        try {
            startAssistantActivity(launchIntent)
        } catch (_: Exception) {
            context.startActivity(launchIntent)
        }
        // Hand off overlay lifecycle cleanly to AssistActivity so touch events reach the sheet
        hide()
    }
}
