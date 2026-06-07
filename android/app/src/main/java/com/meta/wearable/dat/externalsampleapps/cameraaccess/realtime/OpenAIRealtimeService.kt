package com.meta.wearable.dat.externalsampleapps.cameraaccess.realtime

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.meta.wearable.dat.externalsampleapps.cameraaccess.gemini.GeminiConnectionState
import com.meta.wearable.dat.externalsampleapps.cameraaccess.openclaw.GeminiFunctionCall
import com.meta.wearable.dat.externalsampleapps.cameraaccess.openclaw.GeminiToolCall
import com.meta.wearable.dat.externalsampleapps.cameraaccess.openclaw.GeminiToolCallCancellation
import java.io.ByteArrayOutputStream
import java.util.Timer
import java.util.TimerTask
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject

/**
 * OpenAI-Realtime-protocol brain. Serves BOTH GPT Realtime (gpt-realtime-2) and
 * Grok (api.x.ai) — they speak the same protocol, only the base URL + key differ.
 * Implements RealtimeBackend, so it's interchangeable with GeminiLiveService.
 */
class OpenAIRealtimeService(
    private val type: RealtimeBackendType = RealtimeBackendType.OPENAI,
) : RealtimeBackend {
    companion object { private const val TAG = "OpenAIRealtime" }

    private val _connectionState = MutableStateFlow<GeminiConnectionState>(GeminiConnectionState.Disconnected)
    override val connectionState: StateFlow<GeminiConnectionState> = _connectionState.asStateFlow()

    private val _isModelSpeaking = MutableStateFlow(false)
    override val isModelSpeaking: StateFlow<Boolean> = _isModelSpeaking.asStateFlow()

    override var onAudioReceived: ((ByteArray) -> Unit)? = null
    override var onTurnComplete: (() -> Unit)? = null
    override var onInterrupted: (() -> Unit)? = null
    override var onDisconnected: ((String?) -> Unit)? = null
    override var onInputTranscription: ((String) -> Unit)? = null
    override var onOutputTranscription: ((String) -> Unit)? = null
    override var onToolCall: ((GeminiToolCall) -> Unit)? = null
    override var onToolCallCancellation: ((GeminiToolCallCancellation) -> Unit)? = null

    private var webSocket: WebSocket? = null
    private val sendExecutor = Executors.newSingleThreadExecutor()
    private var connectCallback: ((Boolean) -> Unit)? = null
    private var timeoutTimer: Timer? = null

    // Latest camera frame, stored on demand. NOT streamed (vision is on-demand for OpenAI/Grok).
    @Volatile private var latestFrame: Bitmap? = null

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(10, TimeUnit.SECONDS)
        .build()

    override fun connect(callback: (Boolean) -> Unit) {
        val url = RealtimeConfig.websocketURL(type)
        if (url == null) {
            _connectionState.value = GeminiConnectionState.Error("No API key configured for ${type.label}")
            callback(false)
            return
        }
        _connectionState.value = GeminiConnectionState.Connecting
        connectCallback = callback

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer ${RealtimeConfig.keyFor(type)}")
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "WebSocket opened (${type.label})")
                _connectionState.value = GeminiConnectionState.SettingUp
            }
            override fun onMessage(webSocket: WebSocket, text: String) { handleMessage(text) }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) { handleMessage(bytes.utf8()) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val msg = t.message ?: "Unknown error"
                Log.e(TAG, "WebSocket failure: $msg")
                _connectionState.value = GeminiConnectionState.Error(msg)
                _isModelSpeaking.value = false
                resolveConnect(false)
                onDisconnected?.invoke(msg)
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                _connectionState.value = GeminiConnectionState.Disconnected
                _isModelSpeaking.value = false
                resolveConnect(false)
                onDisconnected?.invoke("Connection closed (code $code: $reason)")
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _connectionState.value = GeminiConnectionState.Disconnected
                _isModelSpeaking.value = false
            }
        })

        timeoutTimer = Timer().apply {
            schedule(object : TimerTask() {
                override fun run() {
                    val s = _connectionState.value
                    if (s == GeminiConnectionState.Connecting || s == GeminiConnectionState.SettingUp) {
                        _connectionState.value = GeminiConnectionState.Error("Connection timed out")
                        resolveConnect(false)
                    }
                }
            }, 15000)
        }
    }

    override fun disconnect() {
        timeoutTimer?.cancel()
        timeoutTimer = null
        webSocket?.close(1000, null)
        webSocket = null
        onToolCall = null
        onToolCallCancellation = null
        _connectionState.value = GeminiConnectionState.Disconnected
        _isModelSpeaking.value = false
        resolveConnect(false)
    }

    override fun sendAudio(data: ByteArray) {
        if (_connectionState.value != GeminiConnectionState.Ready) return
        sendExecutor.execute {
            val b64 = Base64.encodeToString(data, Base64.NO_WRAP)
            val json = JSONObject().apply {
                put("type", "input_audio_buffer.append")
                put("audio", b64)
            }
            webSocket?.send(json.toString())
        }
    }

    /** On-demand vision: store the latest frame only. It is NOT sent until sendImageNow(). */
    override fun sendVideoFrame(bitmap: Bitmap) { latestFrame = bitmap }

    /** Phase 2: inject the most recent camera frame as a vision snapshot, then ask for a reply. */
    fun sendImageNow(prompt: String? = null) {
        val frame = latestFrame ?: return
        if (_connectionState.value != GeminiConnectionState.Ready) return
        sendExecutor.execute {
            val baos = ByteArrayOutputStream()
            frame.compress(Bitmap.CompressFormat.JPEG, RealtimeConfig.VIDEO_JPEG_QUALITY, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            val content = JSONArray().put(JSONObject().apply {
                put("type", "input_image")
                put("image_url", "data:image/jpeg;base64,$b64")
            })
            if (prompt != null) {
                content.put(JSONObject().apply { put("type", "input_text"); put("text", prompt) })
            }
            val item = JSONObject().apply {
                put("type", "conversation.item.create")
                put("item", JSONObject().apply {
                    put("type", "message")
                    put("role", "user")
                    put("content", content)
                })
            }
            webSocket?.send(item.toString())
            webSocket?.send(JSONObject().put("type", "response.create").toString())
        }
    }

    /** Accepts the SAME Gemini-shaped toolResponse the existing ToolCallRouter builds. */
    override fun sendToolResponse(response: JSONObject) {
        sendExecutor.execute {
            val fr = response.optJSONObject("toolResponse")?.optJSONArray("functionResponses") ?: return@execute
            for (i in 0 until fr.length()) {
                val item = fr.getJSONObject(i)
                val callId = item.optString("id")
                val out = item.opt("response")?.toString() ?: "{}"
                val msg = JSONObject().apply {
                    put("type", "conversation.item.create")
                    put("item", JSONObject().apply {
                        put("type", "function_call_output")
                        put("call_id", callId)
                        put("output", out)
                    })
                }
                webSocket?.send(msg.toString())
            }
            webSocket?.send(JSONObject().put("type", "response.create").toString())
        }
    }

    override fun sendTextMessage(text: String) {
        if (_connectionState.value != GeminiConnectionState.Ready) return
        sendExecutor.execute {
            val item = JSONObject().apply {
                put("type", "conversation.item.create")
                put("item", JSONObject().apply {
                    put("type", "message")
                    put("role", "user")
                    put("content", JSONArray().put(JSONObject().apply {
                        put("type", "input_text")
                        put("text", text)
                    }))
                })
            }
            webSocket?.send(item.toString())
            webSocket?.send(JSONObject().put("type", "response.create").toString())
        }
    }

    // ── Private ──────────────────────────────────────────────────────────────

    private fun resolveConnect(success: Boolean) {
        val cb = connectCallback
        connectCallback = null
        timeoutTimer?.cancel()
        timeoutTimer = null
        cb?.invoke(success)
    }

    /** The single tool the realtime model can call -> routed to Hermes/OpenClaw via the bridge. */
    private fun executeToolJson(): JSONObject = JSONObject().apply {
        put("type", "function")
        put("name", "execute")
        put("description",
            "Delegate any real-world action or lookup to the connected agent: web search, " +
            "messages, lists, reminders, smart home, research, notes. Use for anything beyond talking. " +
            "Speak a brief acknowledgement first, then call this.")
        put("parameters", JSONObject().apply {
            put("type", "object")
            put("properties", JSONObject().apply {
                put("task", JSONObject().apply {
                    put("type", "string")
                    put("description", "Clear, detailed description of what to do, with all relevant context.")
                })
            })
            put("required", JSONArray().put("task"))
        })
    }

    private fun lookToolJson(): JSONObject = JSONObject().apply {
        put("type", "function")
        put("name", "look")
        put("description", "Capture and look at the user's current camera view to answer a visual question about what they see right now.")
        put("parameters", JSONObject().apply { put("type", "object"); put("properties", JSONObject()) })
    }

    private fun endSessionToolJson(): JSONObject = JSONObject().apply {
        put("type", "function")
        put("name", "end_session")
        put("description", "End the voice session and hang up. Call when the user says goodbye or asks to stop.")
        put("parameters", JSONObject().apply { put("type", "object"); put("properties", JSONObject()) })
    }

    private fun sendSessionUpdate() {
        val session = JSONObject().apply {
            put("type", "session.update")
            put("session", JSONObject().apply {
                put("type", "realtime")
                put("instructions", RealtimeConfig.systemInstruction)
                put("audio", JSONObject().apply {
                    put("input", JSONObject().apply {
                        put("format", JSONObject().apply {
                            put("type", "audio/pcm")
                            put("rate", RealtimeConfig.INPUT_AUDIO_SAMPLE_RATE)
                        })
                        put("turn_detection", JSONObject().apply {
                            put("type", "server_vad")
                            put("threshold", RealtimeConfig.VAD_THRESHOLD)
                            put("prefix_padding_ms", RealtimeConfig.PREFIX_PADDING_MS)
                            put("silence_duration_ms", RealtimeConfig.SILENCE_DURATION_MS)
                        })
                        put("transcription", JSONObject().apply { put("model", "gpt-4o-mini-transcribe") })
                    })
                    put("output", JSONObject().apply {
                        put("format", JSONObject().apply {
                            put("type", "audio/pcm")
                            put("rate", RealtimeConfig.OUTPUT_AUDIO_SAMPLE_RATE)
                        })
                        put("voice", RealtimeConfig.voice)
                    })
                })
                put("tools", JSONArray().put(executeToolJson()).put(lookToolJson()).put(endSessionToolJson()))
            })
        }
        webSocket?.send(session.toString())
    }

    private fun handleMessage(text: String) {
        try {
            val json = JSONObject(text)
            when (json.optString("type")) {
                "session.created" -> {
                    sendSessionUpdate()
                    _connectionState.value = GeminiConnectionState.Ready
                    resolveConnect(true)
                }
                "session.updated" -> { /* config applied */ }

                "input_audio_buffer.speech_started" -> {
                    _isModelSpeaking.value = false
                    onInterrupted?.invoke()
                }

                // GA name first, older beta name as a fallback.
                "response.output_audio.delta", "response.audio.delta" -> {
                    val b64 = json.optString("delta", "")
                    if (b64.isNotEmpty()) {
                        if (!_isModelSpeaking.value) _isModelSpeaking.value = true
                        onAudioReceived?.invoke(Base64.decode(b64, Base64.DEFAULT))
                    }
                }
                "response.output_audio_transcript.delta", "response.audio_transcript.delta" -> {
                    val t = json.optString("delta", "")
                    if (t.isNotEmpty()) onOutputTranscription?.invoke(t)
                }
                "conversation.item.input_audio_transcription.completed" -> {
                    val t = json.optString("transcript", "")
                    if (t.isNotEmpty()) onInputTranscription?.invoke(t)
                }

                "response.function_call_arguments.done" -> {
                    val name = json.optString("name")
                    val callId = json.optString("call_id")
                    val argsStr = json.optString("arguments", "{}")
                    val args = mutableMapOf<String, Any?>()
                    try {
                        val a = JSONObject(argsStr)
                        for (k in a.keys()) args[k] = a.opt(k)
                    } catch (_: Exception) {}
                    if (name.isNotEmpty() && callId.isNotEmpty()) {
                        onToolCall?.invoke(GeminiToolCall(listOf(GeminiFunctionCall(callId, name, args))))
                    }
                }

                "response.done" -> {
                    _isModelSpeaking.value = false
                    onTurnComplete?.invoke()
                }

                "error" -> {
                    val msg = json.optJSONObject("error")?.optString("message") ?: "Realtime error"
                    Log.e(TAG, "API error: $msg")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing message: ${e.message}")
        }
    }
}
