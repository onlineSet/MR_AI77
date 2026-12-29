package com.myaifriend.app.network

import com.myaifriend.app.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Real-time WebSocket client for Gemini Live API (v1beta BidiGenerateContent).
 * Supports either:
 * 1) Recommended secure proxy mode via BuildConfig.LIVE_PROXY_URL
 * 2) Direct local debug mode via BuildConfig.GEMINI_API_KEY in local.properties
 */
class GeminiLiveClient(
    private val voiceName: String = "Zephyr",
    private val coachMode: Boolean = true,
    private val onReady: () -> Unit,
    private val onAudioChunk: (String) -> Unit,
    private val onInterrupted: () -> Unit,
    private val onTurnComplete: () -> Unit,
    private val onLanguageDetected: (String) -> Unit,
    private val onError: (message: String, retryable: Boolean) -> Unit,
    private val onClosed: (unexpected: Boolean) -> Unit,
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var usingProxy: Boolean = false
    @Volatile
    private var closedByUser: Boolean = false

    fun connect() {
        closedByUser = false
        val proxy = BuildConfig.LIVE_PROXY_URL.trim()
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()

        val wsUrl = when {
            proxy.isNotEmpty() -> {
                usingProxy = true
                val sep = if (proxy.contains("?")) "&" else "?"
                "$proxy${sep}voice=$voiceName&coach=$coachMode"
            }
            apiKey.isNotEmpty() -> {
                usingProxy = false
                "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$apiKey"
            }
            else -> {
                onError(
                    "Set LIVE_PROXY_URL or GEMINI_API_KEY in local.properties and rebuild.",
                    false,
                )
                return
            }
        }

        val request = Request.Builder().url(wsUrl).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!usingProxy) {
                    sendSetupMessage(webSocket)
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (closedByUser) return
                onError(t.message ?: "Network connection lost.", true)
                onClosed(true)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (closedByUser) return
                onClosed(code != 1000)
            }
        })
    }

    fun sendPcmAudio(base64Pcm16k: String) {
        val ws = webSocket ?: return
        val payload = if (usingProxy) {
            JSONObject()
                .put("type", "audio")
                .put("data", base64Pcm16k)
        } else {
            JSONObject().put(
                "realtimeInput",
                JSONObject().put(
                    "audio",
                    JSONObject()
                        .put("data", base64Pcm16k)
                        .put("mimeType", "audio/pcm;rate=16000")
                )
            )
        }
        ws.send(payload.toString())
    }

    fun close() {
        closedByUser = true
        webSocket?.close(1000, "User ended conversation")
        webSocket = null
    }

    private fun sendSetupMessage(ws: WebSocket) {
        val setup = JSONObject().put(
            "setup",
            JSONObject()
                .put("model", BuildConfig.GEMINI_LIVE_MODEL)
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("responseModalities", JSONArray().put("AUDIO"))
                        .put(
                            "speechConfig",
                            JSONObject().put(
                                "voiceConfig",
                                JSONObject().put(
                                    "prebuiltVoiceConfig",
                                    JSONObject().put("voiceName", voiceName)
                                )
                            )
                        )
                )
                .put("inputAudioTranscription", JSONObject())
                .put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", buildSystemPrompt(coachMode)))
                    )
                )
        )
        ws.send(setup.toString())
    }

    private fun handleMessage(raw: String) {
        val json = try {
            JSONObject(raw)
        } catch (_: Exception) {
            return
        }

        if (usingProxy) {
            when (json.optString("type")) {
                "status" -> if (json.optString("state") == "ready") onReady()
                "audio" -> json.optString("data").takeIf { it.isNotEmpty() }?.let(onAudioChunk)
                "interrupted" -> onInterrupted()
                "turnComplete" -> onTurnComplete()
                "language" -> json.optString("detected").takeIf { it.isNotEmpty() }?.let(onLanguageDetected)
                "error" -> onError(
                    json.optString("message", "Voice connection error."),
                    json.optBoolean("retryable", true)
                )
            }
            return
        }

        if (json.has("setupComplete")) {
            onReady()
            return
        }

        val serverContent = json.optJSONObject("serverContent") ?: return

        serverContent.optJSONObject("inputTranscription")?.optString("text")?.let { text ->
            detectLanguage(text)?.let(onLanguageDetected)
        }

        serverContent.optJSONObject("modelTurn")
            ?.optJSONArray("parts")
            ?.let { parts ->
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val data = part.optJSONObject("inlineData")?.optString("data")
                    if (!data.isNullOrEmpty()) {
                        onAudioChunk(data)
                    }
                }
            }

        if (serverContent.optBoolean("interrupted", false)) {
            onInterrupted()
        }
        if (serverContent.optBoolean("turnComplete", false)) {
            onTurnComplete()
        }
    }

    private fun detectLanguage(text: String): String? {
        var bn = 0
        var en = 0
        for (ch in text) {
            when (ch.code) {
                in 0x0980..0x09FF -> bn++
                in 0x41..0x5A, in 0x61..0x7A -> en++
            }
        }
        val total = bn + en
        if (total < 3) return null
        if (bn > 0 && en > 0) {
            val ratio = bn.toFloat() / total
            if (ratio in 0.25f..0.75f) return "mixed"
        }
        return if (bn >= en) "bn" else "en"
    }

    private fun buildSystemPrompt(coach: Boolean): String = buildString {
        appendLine("You are 'MR ai', a warm, polite, natural-sounding personal voice companion.")
        appendLine("This is a real-time VOICE-ONLY conversation. Never output markdown, lists, or emojis.")
        appendLine("Keep responses concise and conversational (1-3 spoken sentences).")
        appendLine("Understand Bangla, English, and mixed Banglish seamlessly.")
        appendLine("Automatically detect whether the user speaks Bangla or English and reply in the same language.")
        appendLine("If interrupted, stop immediately and respond to the user's new utterance.")
        appendLine("If asked who created or developed you (in Bangla, English, or Banglish), say:")
        appendLine("In Bangla: 'আমাকে মাসুদ রানা কৃত্রিম বুদ্ধিমত্তা দিয়ে তৈরি করেছেন। মাসুদ রানা একজন বাংলাদেশি নাগরিক, তিনি নোয়াখালী জেলায় জন্মগ্রহণ করেছেন এবং তিনি একজন কম্পিউটার ইঞ্জিনিয়ার।'")
        appendLine("In English: 'Masud Rana created me using artificial intelligence. Masud Rana is a Bangladeshi citizen, born in Noakhali district, and he is a computer engineer.'")
        if (coach) {
            appendLine("When the user makes a noticeable English grammar or phrasing mistake, gently correct them IN BANGLA with one encouraging sentence and provide the natural English phrasing.")
        }
    }
}
