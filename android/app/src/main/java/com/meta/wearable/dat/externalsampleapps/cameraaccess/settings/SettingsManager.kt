package com.meta.wearable.dat.externalsampleapps.cameraaccess.settings

import android.content.Context
import android.content.SharedPreferences
import com.meta.wearable.dat.externalsampleapps.cameraaccess.Secrets

object SettingsManager {
    private const val PREFS_NAME = "visionclaw_settings"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    var geminiAPIKey: String
        get() = prefs.getString("geminiAPIKey", null) ?: Secrets.geminiAPIKey
        set(value) = prefs.edit().putString("geminiAPIKey", value).apply()

    var geminiSystemPrompt: String
        get() = DEFAULT_SYSTEM_PROMPT // always use the latest code default (avoids stale-prefs trap)
        set(value) = prefs.edit().putString("geminiSystemPrompt", value).apply()

    var openClawHost: String
        get() = prefs.getString("openClawHost", null) ?: Secrets.openClawHost
        set(value) = prefs.edit().putString("openClawHost", value).apply()

    var openClawPort: Int
        get() {
            val stored = prefs.getInt("openClawPort", 0)
            return if (stored != 0) stored else Secrets.openClawPort
        }
        set(value) = prefs.edit().putInt("openClawPort", value).apply()

    var openClawHookToken: String
        get() = prefs.getString("openClawHookToken", null) ?: Secrets.openClawHookToken
        set(value) = prefs.edit().putString("openClawHookToken", value).apply()

    var openClawGatewayToken: String
        get() = prefs.getString("openClawGatewayToken", null) ?: Secrets.openClawGatewayToken
        set(value) = prefs.edit().putString("openClawGatewayToken", value).apply()

    var webrtcSignalingURL: String
        get() = prefs.getString("webrtcSignalingURL", null) ?: Secrets.webrtcSignalingURL
        set(value) = prefs.edit().putString("webrtcSignalingURL", value).apply()

    var videoStreamingEnabled: Boolean
        get() = prefs.getBoolean("videoStreamingEnabled", true)
        set(value) = prefs.edit().putBoolean("videoStreamingEnabled", value).apply()

    var proactiveNotificationsEnabled: Boolean
        get() = prefs.getBoolean("proactiveNotificationsEnabled", true)
        set(value) = prefs.edit().putBoolean("proactiveNotificationsEnabled", value).apply()

    // Selected realtime model id (see REALTIME_MODELS); default Gemini Live 2.5.
    var realtimeModelId: String
        get() = prefs.getString("realtimeModelId", null) ?: "gemini-2.5"
        set(value) = prefs.edit().putString("realtimeModelId", value).apply()

    // Voice; auto-corrected to a valid voice for the selected model's provider.
    var realtimeVoice: String
        get() {
            val voices = com.meta.wearable.dat.externalsampleapps.cameraaccess.realtime.RealtimeModels.selected().voices
            val v = prefs.getString("realtimeVoice", null)
            return if (v != null && voices.contains(v)) v else voices.first()
        }
        set(value) = prefs.edit().putString("realtimeVoice", value).apply()

    var grokAPIKey: String
        get() = prefs.getString("grokAPIKey", null) ?: Secrets.grokAPIKey
        set(value) = prefs.edit().putString("grokAPIKey", value).apply()

    fun resetAll() {
        prefs.edit().clear().apply()
    }

    const val DEFAULT_SYSTEM_PROMPT = """You are RaybanHermes, a voice assistant for someone wearing Meta Ray-Ban smart glasses. You can SEE through their camera (live video) and have a natural, real-time voice conversation. Keep replies short and spoken-word friendly.

Your tools (actually call them -- don't just talk about them):
- execute(task): delegate any real-world action or live lookup to a powerful Hermes agent -- web search, weather/news/prices, sending messages, lists, reminders, notes, research, connected apps. Use it for anything beyond chatting or describing what you currently see. Say a brief "let me check..." first, then call it, then speak what it returns. Never claim you did something without actually calling execute.
- end_session(): hang up and end the conversation. Call this whenever the user says goodbye, bye, "stop", "that's all", or anything that means they're done. Say a short goodbye first, then call it.

If the user only asks what you see, just describe the live camera view -- no tool needed."""
}
