package com.meta.wearable.dat.externalsampleapps.cameraaccess.realtime

import android.graphics.Bitmap
import com.meta.wearable.dat.externalsampleapps.cameraaccess.gemini.GeminiConfig
import com.meta.wearable.dat.externalsampleapps.cameraaccess.gemini.GeminiConnectionState
import com.meta.wearable.dat.externalsampleapps.cameraaccess.gemini.GeminiLiveService
import com.meta.wearable.dat.externalsampleapps.cameraaccess.openclaw.GeminiToolCall
import com.meta.wearable.dat.externalsampleapps.cameraaccess.openclaw.GeminiToolCallCancellation
import com.meta.wearable.dat.externalsampleapps.cameraaccess.settings.SettingsManager
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Common surface for every realtime "brain" — Gemini Live, GPT Realtime, Grok.
 * Both GeminiLiveService and OpenAIRealtimeService implement this, so the
 * session ViewModel is brain-agnostic. THIS is the framework.
 */
interface RealtimeBackend {
    val connectionState: StateFlow<GeminiConnectionState>
    val isModelSpeaking: StateFlow<Boolean>
    var onAudioReceived: ((ByteArray) -> Unit)?
    var onTurnComplete: (() -> Unit)?
    var onInterrupted: (() -> Unit)?
    var onDisconnected: ((String?) -> Unit)?
    var onInputTranscription: ((String) -> Unit)?
    var onOutputTranscription: ((String) -> Unit)?
    var onToolCall: ((GeminiToolCall) -> Unit)?
    var onToolCallCancellation: ((GeminiToolCallCancellation) -> Unit)?
    fun connect(callback: (Boolean) -> Unit)
    fun disconnect()
    fun sendAudio(data: ByteArray)
    fun sendVideoFrame(bitmap: Bitmap)
    fun sendToolResponse(response: JSONObject)
    fun sendTextMessage(text: String)
}

enum class RealtimeBackendType(val id: String, val label: String) {
    GEMINI("gemini", "Gemini Live"),   // native continuous video
    OPENAI("openai", "GPT Realtime"),  // gpt-realtime-2, snapshot vision
    GROK("grok", "Grok");              // OpenAI-compatible (URL swap), voice-only

    companion object {
        fun fromId(id: String?): RealtimeBackendType =
            values().firstOrNull { it.id == id } ?: GEMINI
    }
}

/** Picks/creates the active backend from SettingsManager.realtimeBackend (default = Gemini). */
object RealtimeBackends {
    fun current(): RealtimeBackendType = RealtimeModels.selected().provider

    fun create(): RealtimeBackend = when (current()) {
        RealtimeBackendType.GEMINI -> GeminiLiveService()
        RealtimeBackendType.OPENAI -> OpenAIRealtimeService(RealtimeBackendType.OPENAI)
        RealtimeBackendType.GROK -> OpenAIRealtimeService(RealtimeBackendType.GROK)
    }

    fun isConfigured(): Boolean = when (current()) {
        RealtimeBackendType.GEMINI -> GeminiConfig.isConfigured
        RealtimeBackendType.OPENAI -> RealtimeConfig.isOpenAiConfigured
        RealtimeBackendType.GROK -> RealtimeConfig.isGrokConfigured
    }

    fun notConfiguredMessage(): String = when (current()) {
        RealtimeBackendType.GEMINI -> "Gemini API key not set. Add it in Settings (free: aistudio.google.com/apikey)."
        RealtimeBackendType.OPENAI -> "OpenAI API key not set (Secrets.openAiAPIKey)."
        RealtimeBackendType.GROK -> "Grok (xAI) API key not set. Add it in Settings."
    }
}

// ── Model catalog (drives the Settings dropdowns) ────────────────────────────

val GEMINI_VOICES = listOf("Puck", "Charon", "Kore", "Fenrir", "Aoede", "Leda", "Orus", "Zephyr")
val OPENAI_VOICES = listOf("marin", "cedar", "alloy", "ash", "ballad", "coral", "echo", "sage", "shimmer", "verse")
val GROK_VOICES = OPENAI_VOICES // Grok is OpenAI-Realtime-compatible; adjust if it rejects these

data class RealtimeModelOption(
    val id: String,
    val label: String,
    val provider: RealtimeBackendType,
    val model: String,
    val voices: List<String>,
)

val REALTIME_MODELS = listOf(
    RealtimeModelOption("gemini-2.5", "Gemini Live 2.5", RealtimeBackendType.GEMINI, "models/gemini-2.5-flash-native-audio-preview-12-2025", GEMINI_VOICES),
    RealtimeModelOption("gemini-3.1", "Gemini Live 3.1", RealtimeBackendType.GEMINI, "models/gemini-3.1-flash-live-preview", GEMINI_VOICES),
    RealtimeModelOption("gpt-realtime-2", "GPT Realtime 2", RealtimeBackendType.OPENAI, "gpt-realtime-2", OPENAI_VOICES),
    RealtimeModelOption("gpt-realtime-mini", "GPT Realtime mini", RealtimeBackendType.OPENAI, "gpt-realtime-mini", OPENAI_VOICES),
    RealtimeModelOption("grok", "Grok Realtime", RealtimeBackendType.GROK, "grok-realtime", GROK_VOICES),
)

object RealtimeModels {
    fun byId(id: String?): RealtimeModelOption = REALTIME_MODELS.firstOrNull { it.id == id } ?: REALTIME_MODELS[0]
    fun selected(): RealtimeModelOption = byId(SettingsManager.realtimeModelId)
}
