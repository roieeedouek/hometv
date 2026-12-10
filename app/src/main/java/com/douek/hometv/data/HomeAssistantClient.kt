package com.douek.hometv.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Serializable
private data class CachedHaSnapshot(
    val entities: List<HaEntity> = emptyList(),
    val areas: List<HaArea> = emptyList(),
    val entityAreaMap: Map<String, String> = emptyMap(),
)

class HomeAssistantClient(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val cacheFile: File? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    // Share connection pool, dispatcher, and SSLContext with okHttp to cut cold-start overhead
    private val restClient = okHttp.newBuilder()
        .readTimeout(12, TimeUnit.SECONDS)
        .pingInterval(0, TimeUnit.SECONDS)
        .build()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _entities = MutableStateFlow<Map<String, HaEntity>>(emptyMap())
    val entities: StateFlow<Map<String, HaEntity>> = _entities.asStateFlow()

    private val _areas = MutableStateFlow<List<HaArea>>(emptyList())
    val areas: StateFlow<List<HaArea>> = _areas.asStateFlow()

    // Authoritative in-memory store so high-frequency sensor ticks never storm Compose recompositions
    private val entityStore = ConcurrentHashMap<String, HaEntity>()
    private var sensorFlushJob: Job? = null
    private var cacheSaveJob: Job? = null
    private var registrySyncJob: Job? = null

    @Volatile private var baseUrl: String = ""
    @Volatile private var token: String = ""
    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var intentionalDisconnect = false

    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0

    private val msgIdCounter = AtomicInteger(1)
    @Volatile private var getStatesMsgId = -1
    @Volatile private var getAreasMsgId = -1
    @Volatile private var getDevicesMsgId = -1
    @Volatile private var getEntityRegMsgId = -1
    @Volatile private var subscribeMsgId = -1

    @Volatile private var areaById: Map<String, HaArea> = emptyMap()
    @Volatile private var deviceAreaById: Map<String, String> = emptyMap()
    @Volatile private var entityAreaById: Map<String, String> = emptyMap()

    init {
        loadCacheAsync()
    }

    private fun loadCacheAsync() {
        val file = cacheFile ?: return
        if (!file.exists()) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val snap = json.decodeFromString<CachedHaSnapshot>(file.readText())
                if (snap.areas.isNotEmpty() && areaById.isEmpty()) {
                    areaById = snap.areas.associateBy { it.areaId }
                    _areas.value = snap.areas.sortedBy { it.name }
                }
                if (snap.entityAreaMap.isNotEmpty() && entityAreaById.isEmpty()) {
                    entityAreaById = snap.entityAreaMap
                }
                if (snap.entities.isNotEmpty() && entityStore.isEmpty()) {
                    for (e in snap.entities) {
                        entityStore[e.entityId] = attachArea(e)
                    }
                    publishEntitiesSnapshot()
                }
            }
        }
    }

    private fun scheduleCacheSave() {
        val file = cacheFile ?: return
        cacheSaveJob?.cancel()
        cacheSaveJob = scope.launch(Dispatchers.IO) {
            delay(1500)
            runCatching {
                // Persist interactive entities + weather + outdoor temp for instant cold starts
                val toSave = entityStore.values.filter { e ->
                    e.domain in INSTANT_UPDATE_DOMAINS ||
                        e.domain == "weather" ||
                        e.entityId.contains("temperature", ignoreCase = true)
                }
                val snap = CachedHaSnapshot(
                    entities = toSave,
                    areas = _areas.value,
                    entityAreaMap = entityAreaById,
                )
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(json.encodeToString(snap))
                if (!tmp.renameTo(file)) {
                    file.writeText(tmp.readText())
                    tmp.delete()
                }
            }
        }
    }

    fun connect(url: String, accessToken: String) {
        val normalizedUrl = url.trim().trimEnd('/')
        val normalizedToken = accessToken.trim()
        if (normalizedUrl.isBlank() || normalizedToken.isBlank()) {
            _connectionState.value = ConnectionState.Error("Configure Home Assistant URL and Token in Settings")
            return
        }
        baseUrl = normalizedUrl
        token = normalizedToken
        intentionalDisconnect = false
        reconnectAttempt = 0
        reconnectJob?.cancel()
        openWebSocket()
    }

    fun disconnect() {
        intentionalDisconnect = true
        reconnectJob?.cancel()
        sensorFlushJob?.cancel()
        webSocket?.close(1000, "Client closing")
        webSocket = null
        _connectionState.value = ConnectionState.Disconnected
    }

    fun refreshNow() {
        val ws = webSocket
        if (ws != null && _connectionState.value == ConnectionState.Connected) {
            requestInitialData(ws)
        } else if (baseUrl.isNotBlank() && token.isNotBlank()) {
            connect(baseUrl, token)
        }
    }

    private fun openWebSocket() {
        webSocket?.cancel()
        _connectionState.value = ConnectionState.Connecting

        val wsUrl = toWebSocketUrl(baseUrl)
        val request = Request.Builder().url(wsUrl).build()

        webSocket = okHttp.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(ws: WebSocket, text: String) {
                handleWsMessage(ws, text)
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (ws !== webSocket) return
                val msg = t.message ?: response?.message ?: "Connection failed"
                _connectionState.value = ConnectionState.Error(msg)
                scheduleReconnect()
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (ws !== webSocket) return
                if (!intentionalDisconnect) {
                    _connectionState.value = ConnectionState.Disconnected
                    scheduleReconnect()
                }
            }
        })
    }

    private fun scheduleReconnect() {
        if (intentionalDisconnect) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val backoffMs = (1000L shl reconnectAttempt.coerceAtMost(4)).coerceAtMost(15_000L)
            reconnectAttempt++
            delay(backoffMs)
            if (!intentionalDisconnect) {
                openWebSocket()
            }
        }
    }

    private fun handleWsMessage(ws: WebSocket, text: String) {
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        when (root.str("type")) {
            "auth_required" -> {
                val authMsg = buildJsonObject {
                    put("type", "auth")
                    put("access_token", token)
                }
                ws.send(authMsg.toString())
            }
            "auth_ok" -> {
                reconnectAttempt = 0
                _connectionState.value = ConnectionState.Connected
                requestInitialData(ws)
            }
            "auth_invalid" -> {
                val err = root.str("message") ?: "Invalid access token"
                intentionalDisconnect = true
                _connectionState.value = ConnectionState.Error("Auth failed: $err")
                ws.close(1000, "Auth failed")
            }
            "result" -> handleResultMessage(root)
            "event" -> handleEventMessage(root)
        }
    }

    private fun requestInitialData(ws: WebSocket) {
        // Priority 1: get_states + live subscription FIRST for lowest latency UI hydration
        getStatesMsgId = msgIdCounter.getAndIncrement()
        ws.send(buildJsonObject {
            put("id", getStatesMsgId)
            put("type", "get_states")
        }.toString())

        subscribeMsgId = msgIdCounter.getAndIncrement()
        ws.send(buildJsonObject {
            put("id", subscribeMsgId)
            put("type", "subscribe_events")
            put("event_type", "state_changed")
        }.toString())

        // Priority 2: if area map is already cached, defer heavy registry downloads by 6s
        // so startup CPU stays 100% free for smooth frame rendering!
        registrySyncJob?.cancel()
        if (areaById.isNotEmpty() && entityAreaById.isNotEmpty()) {
            registrySyncJob = scope.launch {
                delay(6_000)
                if (webSocket === ws && _connectionState.value == ConnectionState.Connected) {
                    requestRegistries(ws)
                }
            }
        } else {
            requestRegistries(ws)
        }
    }

    private fun requestRegistries(ws: WebSocket) {
        getAreasMsgId = msgIdCounter.getAndIncrement()
        ws.send(buildJsonObject {
            put("id", getAreasMsgId)
            put("type", "config/area_registry/list")
        }.toString())

        getDevicesMsgId = msgIdCounter.getAndIncrement()
        ws.send(buildJsonObject {
            put("id", getDevicesMsgId)
            put("type", "config/device_registry/list")
        }.toString())

        getEntityRegMsgId = msgIdCounter.getAndIncrement()
        ws.send(buildJsonObject {
            put("id", getEntityRegMsgId)
            put("type", "config/entity_registry/list")
        }.toString())
    }

    private fun handleResultMessage(root: JsonObject) {
        val id = root.int("id") ?: return
        val success = root.bool("success") ?: false
        if (!success) return
        val result = root["result"] ?: return

        when (id) {
            getStatesMsgId -> {
                runCatching {
                    val freshIds = HashSet<String>()
                    for (el in result.jsonArray) {
                        val entity = parseEntity(el.jsonObject) ?: continue
                        if (!shouldTrackDomain(entity.domain)) continue
                        freshIds.add(entity.entityId)
                        entityStore[entity.entityId] = attachArea(entity)
                    }
                    entityStore.keys.removeAll { it !in freshIds }
                }
                publishEntitiesSnapshot()
                scheduleCacheSave()
            }
            getAreasMsgId -> {
                val list = parseAreas(result)
                areaById = list.associateBy { it.areaId }
                _areas.value = list.sortedBy { it.name }
                reapplyAreasToEntities()
            }
            getDevicesMsgId -> {
                val map = HashMap<String, String>()
                runCatching {
                    for (el in result.jsonArray) {
                        val obj = el.jsonObject
                        val devId = obj.str("id") ?: continue
                        val areaId = obj.str("area_id") ?: continue
                        map[devId] = areaId
                    }
                }
                deviceAreaById = map
            }
            getEntityRegMsgId -> {
                val map = HashMap<String, String>()
                runCatching {
                    for (el in result.jsonArray) {
                        val obj = el.jsonObject
                        val entityId = obj.str("entity_id") ?: continue
                        val directArea = obj.str("area_id")
                        val devId = obj.str("device_id")
                        val resolved = directArea ?: devId?.let { deviceAreaById[it] }
                        if (resolved != null) {
                            map[entityId] = resolved
                        }
                    }
                }
                entityAreaById = map
                reapplyAreasToEntities()
                scheduleCacheSave()
            }
        }
    }

    private fun handleEventMessage(root: JsonObject) {
        val event = root["event"] as? JsonObject ?: return
        if (event.str("event_type") != "state_changed") return
        val data = event["data"] as? JsonObject ?: return
        val newStateObj = data["new_state"] as? JsonObject ?: return
        val updated = parseEntity(newStateObj) ?: return
        if (!shouldTrackDomain(updated.domain)) return

        val enriched = attachArea(updated)
        val previous = entityStore.put(enriched.entityId, enriched)
        if (previous == enriched) return

        // Interactive entities push to UI immediately (0ms); noisy background sensors coalesce every 2s
        if (enriched.domain in INSTANT_UPDATE_DOMAINS) {
            publishEntitiesSnapshot()
        } else {
            scheduleSensorFlush()
        }
    }

    private fun scheduleSensorFlush() {
        if (sensorFlushJob?.isActive == true) return
        sensorFlushJob = scope.launch {
            delay(2000)
            publishEntitiesSnapshot()
        }
    }

    private fun publishEntitiesSnapshot() {
        _entities.value = HashMap(entityStore)
    }

    private fun reapplyAreasToEntities() {
        if (entityStore.isEmpty()) return
        var changed = false
        for ((k, v) in entityStore) {
            val enriched = attachArea(v)
            if (enriched !== v) {
                entityStore[k] = enriched
                changed = true
            }
        }
        if (changed) {
            publishEntitiesSnapshot()
        }
    }

    private fun attachArea(entity: HaEntity): HaEntity {
        val aid = entityAreaById[entity.entityId] ?: entity.areaId
        val aname = aid?.let { areaById[it]?.name } ?: entity.areaName
        return if (aid == entity.areaId && aname == entity.areaName) entity
        else entity.copy(areaId = aid, areaName = aname)
    }

    suspend fun callService(
        domain: String,
        service: String,
        serviceData: Map<String, JsonElement> = emptyMap(),
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val ws = webSocket
        if (ws != null && _connectionState.value == ConnectionState.Connected) {
            val payload = buildJsonObject {
                put("id", msgIdCounter.getAndIncrement())
                put("type", "call_service")
                put("domain", domain)
                put("service", service)
                put("service_data", JsonObject(serviceData))
            }
            if (ws.send(payload.toString())) {
                return@withContext Result.success(Unit)
            }
        }

        // REST fallback
        runCatching {
            val bodyJson = JsonObject(serviceData).toString()
            val req = Request.Builder()
                .url("$baseUrl/api/services/$domain/$service")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("Content-Type", "application/json")
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()
            restClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code}: ${resp.message}")
                }
            }
        }
    }

    fun applyOptimisticState(entityId: String, newState: String, attrUpdates: Map<String, JsonElement> = emptyMap()) {
        val existing = entityStore[entityId] ?: return
        val mergedAttrs = if (attrUpdates.isEmpty()) {
            existing.attributes
        } else {
            JsonObject(existing.attributes + attrUpdates)
        }
        entityStore[entityId] = existing.copy(state = newState, attributes = mergedAttrs)
        publishEntitiesSnapshot()
    }

    companion object {
        fun shouldTrackDomain(domain: String): Boolean =
            domain in CONTROLLABLE_DOMAINS || domain == "weather"

        fun toWebSocketUrl(httpUrl: String): String {
            val trimmed = httpUrl.trim().trimEnd('/')
            return when {
                trimmed.startsWith("https://", ignoreCase = true) ->
                    "wss://" + trimmed.removePrefix("https://") + "/api/websocket"
                trimmed.startsWith("http://", ignoreCase = true) ->
                    "ws://" + trimmed.removePrefix("http://") + "/api/websocket"
                trimmed.startsWith("wss://", ignoreCase = true) || trimmed.startsWith("ws://", ignoreCase = true) ->
                    if (trimmed.endsWith("/api/websocket")) trimmed else "$trimmed/api/websocket"
                else -> "wss://$trimmed/api/websocket"
            }
        }

        fun parseEntity(obj: JsonObject): HaEntity? {
            val entityId = obj.str("entity_id") ?: return null
            val state = obj.str("state") ?: "unknown"
            val attrs = (obj["attributes"] as? JsonObject) ?: JsonObject(emptyMap())
            val lastUpdated = obj.str("last_updated") ?: ""
            return HaEntity(
                entityId = entityId,
                state = state,
                attributes = attrs,
                lastUpdated = lastUpdated,
            )
        }

        fun parseAreas(result: JsonElement): List<HaArea> {
            val arr = runCatching { result.jsonArray }.getOrNull() ?: return emptyList()
            return arr.mapNotNull { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val id = obj.str("area_id") ?: return@mapNotNull null
                val name = obj.str("name") ?: id
                HaArea(areaId = id, name = name)
            }
        }
    }
}
