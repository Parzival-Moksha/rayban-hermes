package com.meta.wearable.dat.externalsampleapps.cameraaccess.realtime

import com.meta.wearable.dat.externalsampleapps.cameraaccess.Secrets
import com.meta.wearable.dat.externalsampleapps.cameraaccess.settings.SettingsManager

/**
 * Config for the OpenAI-Realtime-protocol brains (GPT Realtime + Grok).
 * GA shapes: nested session.audio.input/output, audio/pcm @ 24 kHz, Bearer auth, no beta header.
 */
object RealtimeConfig {
    const val MODEL = "gpt-realtime-2"
    const val WEBSOCKET_BASE_URL = "wss://api.openai.com/v1/realtime"

    // Grok is OpenAI-Realtime-compatible — same protocol, different base URL + key.
    const val GROK_WEBSOCKET_BASE_URL = "wss://api.x.ai/v1/realtime"
    const val GROK_MODEL = "grok-realtime"   // TODO: verify exact model id at console.x.ai

    const val INPUT_AUDIO_SAMPLE_RATE = 16000  // must match AudioManager capture (GeminiConfig); OpenAI accepts 16k pcm
    const val OUTPUT_AUDIO_SAMPLE_RATE = 24000
    const val VIDEO_JPEG_QUALITY = 60

    const val VAD_THRESHOLD = 0.5
    const val PREFIX_PADDING_MS = 300
    const val SILENCE_DURATION_MS = 500

    val VOICES = listOf("marin", "cedar", "alloy", "ash", "ballad", "coral", "echo", "sage", "shimmer", "verse")
    val voice: String get() = SettingsManager.realtimeVoice.ifBlank { "marin" }

    val apiKey: String get() = Secrets.openAiAPIKey
    val grokApiKey: String get() = SettingsManager.grokAPIKey

    val isOpenAiConfigured: Boolean get() = apiKey.isNotBlank() && apiKey.startsWith("sk-")
    val isGrokConfigured: Boolean get() = grokApiKey.isNotBlank() && grokApiKey != "YOUR_XAI_GROK_KEY"
    val isConfigured: Boolean get() = isOpenAiConfigured // back-compat alias

    fun websocketURL(type: RealtimeBackendType): String? {
        val model = RealtimeModels.selected().model
        return when (type) {
            RealtimeBackendType.GROK -> if (isGrokConfigured) "$GROK_WEBSOCKET_BASE_URL?model=$model" else null
            else -> if (isOpenAiConfigured) "$WEBSOCKET_BASE_URL?model=$model" else null
        }
    }

    fun keyFor(type: RealtimeBackendType): String = if (type == RealtimeBackendType.GROK) grokApiKey else apiKey

    val systemInstruction: String get() = DEFAULT_SYSTEM_PROMPT

    const val DEFAULT_SYSTEM_PROMPT =
        "You are RaybanHermes, a voice assistant for someone wearing Meta Ray-Ban smart glasses. " +
        "You can see through their camera and talk in real time. Keep replies short and spoken-word friendly. " +
        "Your tools (actually call them): " +
        "execute(task) -> delegate to a powerful Hermes agent for real-world actions and live info (web search, weather, " +
        "messages, lists, reminders, research); say a brief acknowledgement, call it, then speak the result. " +
        "look() -> capture and look at the current camera view to answer a visual question about what they see. " +
        "end_session() -> hang up when the user says goodbye/stop/that's all (say a short goodbye first). " +
        "Never claim you acted without actually calling the tool. To describe what you currently see, no tool is needed."
}
