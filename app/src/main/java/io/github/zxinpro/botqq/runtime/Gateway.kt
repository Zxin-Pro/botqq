package io.github.zxinpro.botqq.runtime

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * QQ 官方机器人 WebSocket 网关客户端。
 *
 * 协议：Hello(op 10) -> Identify(op 2) / Resume(op 6) -> Dispatch(op 0)；
 * 心跳 op 1，收到 op 7 重连、op 9 重新鉴权。
 */
class Gateway(
    private val scope: CoroutineScope,
    private val tokenProvider: suspend () -> String,
    private val gatewayUrlProvider: suspend () -> String,
    private val onEvent: (String, JSONObject) -> Unit,
    private val onState: (ConnState) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var ws: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var stopped = true
    private var sessionId: String? = null
    private var lastSeq: Long? = null
    private var heartbeatInterval = 30_000L
    private var attempt = 0
    private var token = ""

    fun start() {
        stopped = false
        attempt = 0
        connect()
    }

    fun stop() {
        stopped = true
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        runCatching { ws?.close(1000, "bye") }
        ws = null
        sessionId = null
        lastSeq = null
        onState(ConnState.DISCONNECTED)
    }

    private fun connect() {
        if (stopped) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            try {
                token = tokenProvider()
                val url = gatewayUrlProvider()
                onState(if (sessionId == null) ConnState.CONNECTING else ConnState.RECONNECTING)
                ws = client.newWebSocket(Request.Builder().url(url).build(), listener)
            } catch (e: Exception) {
                scheduleReconnect()
            }
        }
    }

    private val listener = object : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, text: String) {
            handleMessage(text)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (!stopped) scheduleReconnect()
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (!stopped) scheduleReconnect()
        }
    }

    private fun handleMessage(text: String) {
        val json = runCatching { JSONObject(text) }.getOrNull() ?: return
        when (json.optInt("op", -1)) {
            10 -> {
                heartbeatInterval = json.optJSONObject("d")?.optLong("heartbeat_interval", 30_000L) ?: 30_000L
                startHeartbeat()
                val sid = sessionId
                if (sid != null) {
                    val d = JSONObject()
                        .put("token", "QQBot $token")
                        .put("session_id", sid)
                        .put("seq", lastSeq ?: 0L)
                    ws?.send(JSONObject().put("op", 6).put("d", d).toString())
                } else {
                    identify()
                }
            }
            11 -> Unit // Heartbeat ACK
            0 -> {
                val s = json.optLong("s", -1L)
                if (s >= 0) lastSeq = s
                val t = json.optString("t")
                val d = json.optJSONObject("d") ?: JSONObject()
                when (t) {
                    "READY" -> {
                        sessionId = d.optString("session_id").takeIf { it.isNotBlank() }
                        attempt = 0
                        onState(ConnState.CONNECTED)
                    }
                    "RESUMED" -> {
                        attempt = 0
                        onState(ConnState.CONNECTED)
                    }
                    else -> scope.launch { onEvent(t, d) }
                }
            }
            7 -> { // Reconnect
                ws?.close(4000, "reconnect")
                scheduleReconnect(100)
            }
            9 -> { // Invalid Session
                sessionId = null
                lastSeq = null
                ws?.close(4000, "invalid session")
                scheduleReconnect(1500)
            }
            else -> Unit
        }
    }

    private fun identify() {
        val d = JSONObject()
            .put("token", "QQBot $token")
            .put("intents", INTENTS)
            .put("shard", JSONArray().put(0).put(1))
            .put(
                "properties",
                JSONObject()
                    .put("\$os", "android")
                    .put("\$browser", "botqq")
                    .put("\$device", "botqq")
            )
        ws?.send(JSONObject().put("op", 2).put("d", d).toString())
    }

    private fun startHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && !stopped) {
                delay(heartbeatInterval)
                val seq = lastSeq
                val d: Any = seq ?: JSONObject.NULL
                ws?.send(JSONObject().put("op", 1).put("d", d).toString())
            }
        }
    }

    private fun scheduleReconnect(fixedDelayMs: Long? = null) {
        if (stopped) return
        onState(ConnState.RECONNECTING)
        val wait = fixedDelayMs ?: minOf(30_000L, 1_000L * (1L shl minOf(attempt, 5)))
        attempt++
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(wait)
            connect()
        }
    }

    companion object {
        /** 群聊/单聊事件 + 频道私信事件。 */
        const val INTENTS = (1 shl 25) or (1 shl 12)
    }
}
