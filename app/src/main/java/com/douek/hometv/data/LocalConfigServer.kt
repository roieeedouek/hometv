package com.douek.hometv.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

@Serializable
private data class WebEntitySummary(
    val entityId: String,
    val friendlyName: String,
    val domain: String,
    val state: String,
    val areaName: String? = null,
)

@Serializable
private data class WebConfigPayload(
    val config: DashboardConfig,
    val entities: List<WebEntitySummary>,
    val areas: List<String>,
)

/**
 * Lightweight local HTTP server on port 8765 so the user can also configure tabs,
 * entities, and Home Assistant credentials from their phone or PC browser
 * (in addition to full TV remote customization directly on the TV).
 */
class LocalConfigServer(
    private val port: Int = 8765,
    private val getConfig: () -> DashboardConfig,
    private val getEntities: () -> Map<String, HaEntity>,
    private val getAreas: () -> List<HaArea>,
    private val onSaveConfig: (DashboardConfig) -> Unit,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    fun start() {
        if (acceptJob?.isActive == true) return
        acceptJob = scope.launch {
            runCatching {
                val ss = ServerSocket(port)
                serverSocket = ss
                while (isActive && !ss.isClosed) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: break
                    launch { handleClient(client) }
                }
            }
        }
    }

    fun stop() {
        acceptJob?.cancel()
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    fun getServerUrl(): String? {
        val ip = findLocalIpv4() ?: return null
        return "http://$ip:$port"
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 5000
            val input = BufferedInputStream(s.getInputStream())
            val headerBytes = ByteArrayOutputStream()
            var prev3 = 0
            var prev2 = 0
            var prev1 = 0
            while (true) {
                val b = input.read()
                if (b == -1) return
                headerBytes.write(b)
                if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) break
                prev3 = prev2; prev2 = prev1; prev1 = b
                if (headerBytes.size() > 65536) return
            }

            val headerText = headerBytes.toString("UTF-8")
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1].substringBefore('?')

            val contentLength = lines
                .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                ?.substringAfter(':')?.trim()?.toIntOrNull() ?: 0

            val body = if (contentLength in 1..2_000_000) {
                val buf = ByteArray(contentLength)
                var offset = 0
                while (offset < contentLength) {
                    val read = input.read(buf, offset, contentLength - offset)
                    if (read == -1) break
                    offset += read
                }
                String(buf, 0, offset, Charsets.UTF_8)
            } else ""

            val (status, contentType, respBody) = when {
                (method == "GET" || method == "HEAD") && (path == "/" || path == "/index.html") ->
                    Triple("200 OK", "text/html; charset=utf-8", WEB_UI_HTML)

                method == "GET" && path == "/api/config" -> {
                    val cfg = getConfig()
                    val ents = getEntities().values
                        .filter { it.domain in CONTROLLABLE_DOMAINS }
                        .sortedWith(compareBy({ it.areaName ?: "zzz" }, { it.domain }, { it.friendlyName }))
                        .map {
                            WebEntitySummary(
                                entityId = it.entityId,
                                friendlyName = it.friendlyName,
                                domain = it.domain,
                                state = it.displayState(),
                                areaName = it.areaName,
                            )
                        }
                    val areaNames = getAreas().map { it.name }.sorted()
                    val payload = WebConfigPayload(
                        config = cfg.copy(haToken = if (cfg.haToken.isNotBlank()) "********" else ""),
                        entities = ents,
                        areas = areaNames,
                    )
                    Triple("200 OK", "application/json; charset=utf-8", json.encodeToString(payload))
                }

                method == "POST" && path == "/api/config" -> {
                    runCatching {
                        val incoming = json.decodeFromString<DashboardConfig>(body)
                        val current = getConfig()
                        val preservedToken = if (incoming.haToken == "********" || incoming.haToken.isBlank()) {
                            current.haToken
                        } else {
                            incoming.haToken.trim()
                        }
                        val cleanTabs = incoming.tabs.ifEmpty { current.tabs }
                        onSaveConfig(
                            incoming.copy(
                                haUrl = incoming.haUrl.ifBlank { current.haUrl }.trimEnd('/'),
                                haToken = preservedToken,
                                tabs = cleanTabs,
                            ),
                        )
                        Triple("200 OK", "application/json; charset=utf-8", """{"ok":true}""")
                    }.getOrElse { err ->
                        Triple("400 Bad Request", "application/json; charset=utf-8", """{"ok":false,"error":"${err.message?.replace("\"", "'")}"}""")
                    }
                }

                else -> Triple("404 Not Found", "text/plain", "Not Found")
            }

            val bytes = respBody.toByteArray(Charsets.UTF_8)
            val responseHeader = buildString {
                append("HTTP/1.1 $status\r\n")
                append("Content-Type: $contentType\r\n")
                append("Content-Length: ${bytes.size}\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Connection: close\r\n\r\n")
            }
            val out = s.getOutputStream()
            out.write(responseHeader.toByteArray(Charsets.UTF_8))
            out.write(bytes)
            out.flush()
        }
    }

    companion object {
        fun findLocalIpv4(): String? {
            return runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: return null
                ifaces
                    .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                    .flatMap { it.inetAddresses.toList() }
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?.hostAddress
            }.getOrNull()
        }

        private val WEB_UI_HTML = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1"/>
<title>HomeTV Configurator</title>
<style>
  body { font-family: system-ui, -apple-system, sans-serif; background:#0B1018; color:#F1F5F9; margin:0; padding:20px; max-width:960px; margin:0 auto; }
  h1 { color:#38BDF8; margin:0 0 6px; }
  p.sub { color:#94A3B8; margin:0 0 20px; }
  .card { background:#141C27; border:1px solid #243247; border-radius:14px; padding:16px; margin-bottom:16px; }
  .row { display:flex; gap:10px; flex-wrap:wrap; align-items:center; }
  input, select, button { font:inherit; border-radius:10px; border:1px solid #334155; padding:9px 12px; background:#0F172A; color:#F8FAFC; }
  button { cursor:pointer; background:#1E293B; font-weight:600; }
  button.primary { background:#38BDF8; color:#081018; border:none; }
  button.danger { background:#7F1D1D; border-color:#991B1B; }
  button.pill.active { background:#38BDF8; color:#081018; border-color:#38BDF8; }
  .entity-grid { display:grid; grid-template-columns:repeat(auto-fill, minmax(260px, 1fr)); gap:8px; margin-top:12px; max-height:460px; overflow:auto; }
  .ent { display:flex; align-items:center; gap:10px; padding:10px; border-radius:10px; background:#0F172A; border:1px solid #1E293B; cursor:pointer; }
  .ent.selected { border-color:#38BDF8; background:#12253A; }
  .ent small { color:#94A3B8; display:block; font-size:12px; }
  .toast { position:fixed; bottom:20px; right:20px; background:#10B981; color:#06281E; padding:12px 18px; border-radius:10px; font-weight:700; display:none; }
</style>
</head>
<body>
  <h1>HomeTV Dashboard Setup</h1>
  <p class="sub">Edit tabs and entities from your phone or PC — changes apply immediately on your TV.</p>

  <div class="card">
    <div class="row" style="justify-content:space-between">
      <strong>Tabs</strong>
      <div class="row">
        <input id="newTabName" placeholder="New tab name..." style="width:180px"/>
        <button onclick="addTab()">+ Add Tab</button>
        <button class="primary" onclick="saveConfig()">Save to TV</button>
      </div>
    </div>
    <div id="tabBar" class="row" style="margin-top:12px"></div>
    <div id="tabControls" class="row" style="margin-top:12px"></div>
  </div>

  <div class="card">
    <div class="row">
      <input id="search" placeholder="Search entities..." oninput="renderEntities()" style="flex:1; min-width:180px"/>
      <select id="domainFilter" onchange="renderEntities()">
        <option value="">All types</option>
        <option value="light">Lights</option>
        <option value="climate">Climate / AC</option>
        <option value="cover">Covers / Shutters</option>
        <option value="switch">Switches</option>
        <option value="vacuum">Vacuum</option>
        <option value="script">Scripts</option>
        <option value="media_player">Media</option>
        <option value="sensor">Sensors</option>
      </select>
      <select id="areaFilter" onchange="renderEntities()"><option value="">All areas</option></select>
      <label class="row" style="gap:6px"><input type="checkbox" id="onlySelected" onchange="renderEntities()"/> Selected only</label>
    </div>
    <div id="entityGrid" class="entity-grid"></div>
  </div>

  <div class="card">
    <strong>Home Assistant Connection</strong>
    <div class="row" style="margin-top:10px">
      <input id="haUrl" placeholder="http://homeassistant.local:8123" style="flex:1; min-width:240px"/>
      <input id="haToken" type="password" placeholder="Long-Lived Access Token" style="flex:1; min-width:240px"/>
      <label class="row" style="gap:6px"><input type="checkbox" id="showUnavail"/> Show unavailable</label>
    </div>
  </div>

  <div id="toast" class="toast">Saved to TV!</div>

<script>
let state = null;
let activeTabIdx = 0;

async function init() {
  const res = await fetch('/api/config');
  state = await res.json();
  document.getElementById('haUrl').value = state.config.haUrl || '';
  document.getElementById('haToken').value = state.config.haToken || '';
  document.getElementById('showUnavail').checked = !!state.config.showUnavailable;
  const af = document.getElementById('areaFilter');
  (state.areas || []).forEach(a => {
    const opt = document.createElement('option'); opt.value = a; opt.textContent = a; af.appendChild(opt);
  });
  renderTabs();
  renderEntities();
}

function renderTabs() {
  const bar = document.getElementById('tabBar');
  bar.innerHTML = '';
  state.config.tabs.forEach((t, idx) => {
    const b = document.createElement('button');
    b.className = 'pill' + (idx === activeTabIdx ? ' active' : '');
    b.textContent = t.title + ' (' + t.entityIds.length + ')';
    b.onclick = () => { activeTabIdx = idx; renderTabs(); renderEntities(); };
    bar.appendChild(b);
  });
  const tab = state.config.tabs[activeTabIdx];
  const ctrl = document.getElementById('tabControls');
  ctrl.innerHTML = '';
  if (!tab) return;
  const inp = document.createElement('input');
  inp.value = tab.title;
  inp.oninput = (e) => { tab.title = e.target.value; renderTabs(); };
  ctrl.appendChild(inp);
  if (activeTabIdx > 0) {
    const l = document.createElement('button'); l.textContent = '← Move Left';
    l.onclick = () => { const [x] = state.config.tabs.splice(activeTabIdx, 1); state.config.tabs.splice(activeTabIdx - 1, 0, x); activeTabIdx--; renderTabs(); };
    ctrl.appendChild(l);
  }
  if (activeTabIdx < state.config.tabs.length - 1) {
    const r = document.createElement('button'); r.textContent = 'Move Right →';
    r.onclick = () => { const [x] = state.config.tabs.splice(activeTabIdx, 1); state.config.tabs.splice(activeTabIdx + 1, 0, x); activeTabIdx++; renderTabs(); };
    ctrl.appendChild(r);
  }
  if (state.config.tabs.length > 1) {
    const d = document.createElement('button'); d.className = 'danger'; d.textContent = 'Delete Tab';
    d.onclick = () => { state.config.tabs.splice(activeTabIdx, 1); activeTabIdx = Math.max(0, activeTabIdx - 1); renderTabs(); renderEntities(); };
    ctrl.appendChild(d);
  }
}

function addTab() {
  const inp = document.getElementById('newTabName');
  const title = inp.value.trim() || ('Tab ' + (state.config.tabs.length + 1));
  state.config.tabs.push({ id: 'tab_' + Date.now(), title, icon: 'star', entityIds: [] });
  inp.value = '';
  activeTabIdx = state.config.tabs.length - 1;
  renderTabs(); renderEntities();
}

function renderEntities() {
  const grid = document.getElementById('entityGrid');
  grid.innerHTML = '';
  const tab = state.config.tabs[activeTabIdx];
  if (!tab) return;
  const q = document.getElementById('search').value.toLowerCase();
  const dom = document.getElementById('domainFilter').value;
  const area = document.getElementById('areaFilter').value;
  const onlySel = document.getElementById('onlySelected').checked;
  const selectedSet = new Set(tab.entityIds);

  state.entities.filter(e => {
    if (dom && e.domain !== dom) return false;
    if (area && e.areaName !== area) return false;
    if (onlySel && !selectedSet.has(e.entityId)) return false;
    if (q && !(e.friendlyName.toLowerCase().includes(q) || e.entityId.toLowerCase().includes(q))) return false;
    return true;
  }).forEach(e => {
    const isSel = selectedSet.has(e.entityId);
    const div = document.createElement('div');
    div.className = 'ent' + (isSel ? ' selected' : '');
    div.innerHTML = '<input type="checkbox" ' + (isSel ? 'checked' : '') + ' style="pointer-events:none"/><div><strong>' + e.friendlyName + '</strong><small>' + (e.areaName ? e.areaName + ' · ' : '') + e.domain + ' · ' + e.state + '</small></div>';
    div.onclick = () => {
      if (selectedSet.has(e.entityId)) {
        tab.entityIds = tab.entityIds.filter(id => id !== e.entityId);
      } else {
        tab.entityIds.push(e.entityId);
      }
      renderTabs(); renderEntities();
    };
    grid.appendChild(div);
  });
}

async function saveConfig() {
  state.config.haUrl = document.getElementById('haUrl').value.trim();
  state.config.haToken = document.getElementById('haToken').value.trim();
  state.config.showUnavailable = document.getElementById('showUnavail').checked;
  const res = await fetch('/api/config', { method:'POST', headers:{'Content-Type':'application/json'}, body: JSON.stringify(state.config) });
  if (res.ok) {
    const t = document.getElementById('toast'); t.style.display = 'block';
    setTimeout(() => t.style.display = 'none', 2500);
  }
}

init();
</script>
</body>
</html>
        """.trimIndent()
    }
}
