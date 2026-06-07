package com.meta.wearable.dat.externalsampleapps.cameraaccess.gemini

import com.meta.wearable.dat.externalsampleapps.cameraaccess.Secrets
import com.meta.wearable.dat.externalsampleapps.cameraaccess.settings.SettingsManager

object GeminiConfig {
    const val WEBSOCKET_BASE_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    val MODEL: String
        get() = com.meta.wearable.dat.externalsampleapps.cameraaccess.realtime.RealtimeModels.selected().model

    val voice: String
        get() = SettingsManager.realtimeVoice

    const val INPUT_AUDIO_SAMPLE_RATE = 16000 // single capture rate for all backends; OpenAI session is told to match
    const val OUTPUT_AUDIO_SAMPLE_RATE = 24000
    const val AUDIO_CHANNELS = 1
    const val AUDIO_BITS_PER_SAMPLE = 16

    const val VIDEO_FRAME_INTERVAL_MS = 1000L
    const val VIDEO_JPEG_QUALITY = 50

    val systemInstruction: String
        get() = SettingsManager.geminiSystemPrompt

    val apiKey: String
        get() = SettingsManager.geminiAPIKey

    // Hermes connection comes straight from Secrets (dev-controlled) to avoid stale SharedPreferences overriding it.
    val openClawHost: String
        get() = Secrets.openClawHost

    val openClawPort: Int
        get() = Secrets.openClawPort

    val openClawHookToken: String
        get() = Secrets.openClawHookToken

    val openClawGatewayToken: String
        get() = Secrets.openClawGatewayToken

    fun websocketURL(): String? {
        if (apiKey == "YOUR_GEMINI_API_KEY" || apiKey.isEmpty()) return null
        return "$WEBSOCKET_BASE_URL?key=$apiKey"
    }

    val isConfigured: Boolean
        get() = apiKey != "YOUR_GEMINI_API_KEY" && apiKey.isNotEmpty()

    val isOpenClawConfigured: Boolean
        get() = openClawHost.isNotBlank() && openClawHost != "http://YOUR_MAC_HOSTNAME.local"
}
