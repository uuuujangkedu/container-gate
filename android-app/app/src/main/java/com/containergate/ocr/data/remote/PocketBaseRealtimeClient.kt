package com.containergate.ocr.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

enum class RealtimeStatus {
    OFFLINE,
    CONNECTING,
    LIVE,
    RECONNECTING
}

data class RemoteLoginEvent(
    val userId: String,
    val clientType: String,
    val deviceLabel: String,
    val ipAddress: String,
    val sessionId: String,
    val created: String
)

/**
 * Lightweight PocketBase SSE Realtime client using OkHttp streaming.
 * Subscribes to gate_transactions, container_items, and login_events collections.
 */
class PocketBaseRealtimeClient(
    private val onConnected: () -> Unit,
    private val onRemoteChange: () -> Unit,
    private val onLoginEvent: (RemoteLoginEvent) -> Unit = {}
) {
    private val sseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val apiClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeCall = AtomicReference<Call?>(null)
    private var connectionJob: Job? = null
    private var currentKey: String? = null

    private val _status = MutableStateFlow(RealtimeStatus.OFFLINE)
    val status: StateFlow<RealtimeStatus> = _status.asStateFlow()

    @Synchronized
    fun start(serverUrl: String, authToken: String) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        if (cleanUrl.isBlank() || authToken.isBlank()) {
            stop()
            return
        }
        val key = "$cleanUrl|$authToken"
        if (currentKey == key && connectionJob?.isActive == true) {
            return
        }

        stopInternal(resetStatus = false)
        currentKey = key
        _status.value = RealtimeStatus.CONNECTING

        connectionJob = scope.launch {
            var backoffMs = 2_000L
            while (isActive) {
                var reachedConnected = false
                try {
                    streamLoop(
                        baseUrl = cleanUrl,
                        authToken = authToken,
                        onSubscribed = {
                            reachedConnected = true
                            backoffMs = 2_000L
                            _status.value = RealtimeStatus.LIVE
                            onConnected()
                        }
                    )
                } catch (_: IOException) {
                    // Transient network drop; handled by reconnect loop below
                } catch (_: Exception) {
                    // Unexpected parse/protocol error; retry with backoff
                }

                if (!isActive) break
                _status.value = if (reachedConnected) RealtimeStatus.RECONNECTING else RealtimeStatus.RECONNECTING
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(15_000L)
            }
        }
    }

    @Synchronized
    fun stop() {
        stopInternal(resetStatus = true)
    }

    private fun stopInternal(resetStatus: Boolean) {
        currentKey = null
        connectionJob?.cancel()
        connectionJob = null
        activeCall.getAndSet(null)?.cancel()
        if (resetStatus) {
            _status.value = RealtimeStatus.OFFLINE
        }
    }

    private suspend fun streamLoop(
        baseUrl: String,
        authToken: String,
        onSubscribed: () -> Unit
    ) {
        val request = Request.Builder()
            .url("$baseUrl/api/realtime")
            .header("Accept", "text/event-stream")
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        val call = sseClient.newCall(request)
        activeCall.set(call)

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Realtime SSE failed with HTTP ${response.code}")
                }
                val source = response.body?.source() ?: throw IOException("Empty SSE body")
                var eventName = ""
                var eventId = ""
                val dataBuffer = StringBuilder()

                while (currentCoroutineContext().isActive) {
                    val line = source.readUtf8Line() ?: break
                    when {
                        line.isEmpty() -> {
                            val data = dataBuffer.toString().trim()
                            if (eventName.isNotEmpty() || data.isNotEmpty()) {
                                handleSseEvent(
                                    baseUrl = baseUrl,
                                    authToken = authToken,
                                    eventName = eventName,
                                    eventId = eventId,
                                    data = data,
                                    onSubscribed = onSubscribed
                                )
                            }
                            eventName = ""
                            eventId = ""
                            dataBuffer.setLength(0)
                        }
                        line.startsWith(":") -> {
                            // SSE comment / heartbeat
                        }
                        line.startsWith("event:") -> {
                            eventName = line.removePrefix("event:").trim()
                        }
                        line.startsWith("id:") -> {
                            eventId = line.removePrefix("id:").trim()
                        }
                        line.startsWith("data:") -> {
                            if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                            dataBuffer.append(line.removePrefix("data:").trim())
                        }
                    }
                }
            }
        } finally {
            activeCall.compareAndSet(call, null)
        }
    }

    private fun handleSseEvent(
        baseUrl: String,
        authToken: String,
        eventName: String,
        eventId: String,
        data: String,
        onSubscribed: () -> Unit
    ) {
        if (eventName == "PB_CONNECT") {
            val clientId = runCatching {
                JSONObject(data).optString("clientId", "")
            }.getOrDefault("").ifBlank { eventId }

            if (clientId.isBlank()) {
                throw IOException("Missing clientId in PB_CONNECT")
            }
            subscribeTopics(baseUrl, authToken, clientId)
            onSubscribed()
            return
        }

        if (
            eventName.startsWith("gate_transactions") ||
            eventName.startsWith("container_items")
        ) {
            onRemoteChange()
            return
        }

        if (eventName.startsWith("login_events")) {
            runCatching {
                val root = JSONObject(data)
                if (root.optString("action", "") != "create") return
                val rec = root.optJSONObject("record") ?: return
                onLoginEvent(
                    RemoteLoginEvent(
                        userId = rec.optString("user", ""),
                        clientType = rec.optString("client_type", "web").lowercase(),
                        deviceLabel = rec.optString("device_label", "Perangkat lain"),
                        ipAddress = rec.optString("ip_address", "-"),
                        sessionId = rec.optString("session_id", ""),
                        created = rec.optString("created", "")
                    )
                )
            }
        }
    }

    private fun subscribeTopics(baseUrl: String, authToken: String, clientId: String) {
        val payload = JSONObject()
            .put("clientId", clientId)
            .put(
                "subscriptions",
                JSONArray()
                    .put("gate_transactions/*")
                    .put("container_items/*")
                    .put("login_events/*")
            )
            .toString()

        val req = Request.Builder()
            .url("$baseUrl/api/realtime")
            .header("Authorization", authToken)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        apiClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                throw IOException("Realtime subscribe failed (HTTP ${res.code})")
            }
        }
    }
}
