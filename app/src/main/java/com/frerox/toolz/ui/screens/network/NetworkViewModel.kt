/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.frerox.toolz.ui.screens.network

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.frerox.toolz.data.network.DnsProvider
import com.frerox.toolz.data.network.NetworkDevice
import com.frerox.toolz.data.network.NetworkPowerUiState
import com.frerox.toolz.data.network.PingSample
import com.frerox.toolz.data.network.PublicIpInfo
import com.frerox.toolz.data.network.SpeedTestResult
import com.frerox.toolz.data.network.StabilityInfo
import com.frerox.toolz.data.network.TopologyEdge
import com.frerox.toolz.data.network.TopologyNode
import com.frerox.toolz.data.network.NetworkTopology
import com.frerox.toolz.data.settings.SettingsRepository
import com.frerox.toolz.util.network.DnsEngine
import com.frerox.toolz.util.network.NetworkHealthEngine
import com.frerox.toolz.util.network.NetworkMonitor
import com.frerox.toolz.util.network.NetworkScanner
import com.frerox.toolz.util.network.PrivilegedNetworkManager
import com.frerox.toolz.util.network.SpeedTestEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.InetAddress
import java.net.URL
import javax.inject.Inject
import kotlin.math.abs
import kotlin.system.measureTimeMillis

@HiltViewModel
class NetworkViewModel @Inject constructor(
    private val networkMonitor: NetworkMonitor,
    private val dnsEngine: DnsEngine,
    private val networkScanner: NetworkScanner,
    private val speedTestEngine: SpeedTestEngine,
    private val privilegedNetworkManager: PrivilegedNetworkManager,
    private val settingsRepository: SettingsRepository,
    private val healthEngine: NetworkHealthEngine,
    private val gate: com.frerox.toolz.data.developer.SpoofGate,
) : ViewModel() {

    private val performanceMode = settingsRepository.performanceMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = false
    )

    private val _uiState = MutableStateFlow(
        NetworkPowerUiState(
            privateDnsMode = "Automatic",
            dnsResults = dnsEngine.providerLibrary().map { provider ->
                com.frerox.toolz.data.network.DnsBenchmarkResult(provider = provider)
            }
        )
    )
    val uiState: StateFlow<NetworkPowerUiState> = _uiState.asStateFlow()

    private val _terminalLogs = MutableStateFlow<List<String>>(emptyList())
    val terminalLogs: StateFlow<List<String>> = _terminalLogs.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var dnsJob: Job? = null
    private var publicIpJob: Job? = null
    private var speedJob: Job? = null

    /** P6: privileged/ping telemetry pauses when suite is backgrounded. */
    @Volatile private var screenActive = true
    fun setScreenActive(active: Boolean) { screenActive = active }
    private var deviceScanJob: Job? = null

    init {
        // DEV-SPOOF: live switch + live params — sandbox freezes all monitors,
        // cancels in-flight real jobs, fixture takes over.
        viewModelScope.launch {
            combine(
                gate.active(com.frerox.toolz.data.developer.DevToolId.NETWORK),
                gate.params,
            ) { spoofed, _ -> spoofed }.collect { spoofed ->
                if (spoofed) {
                    dnsJob?.cancel()
                    publicIpJob?.cancel()
                    speedJob?.cancel()
                    deviceScanJob?.cancel()
                    traceJob?.cancel()
                    emitSpoofNet()
                }
            }
        }
        observeWifi()
        startPrivilegedStateMonitor()
        startPingMonitor()
        startTelemetryRefresh()
        refreshSuite()
    }

    /** True when the call must NOT run: logs + returns true. */
    private fun blockedBySpoof(what: String): Boolean {
        if (!gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.NETWORK)) return false
        appendLog("[SANDBOX] blocked $what — sandbox active (local only)")
        return true
    }

    private fun emitSpoofNet() {
        // Fixture: terrible hotel Wi-Fi. RAM-only, zero packets sent.
        val p = gate.params.value
        val now = System.currentTimeMillis()
        updateState {
            copy(
                wifiState = com.frerox.toolz.data.network.WifiInfoState(
                    rssi = -110,
                    linkSpeed = 12,
                    gateway = "192.0.2.1",
                    ssid = p.networkSsid,
                    bssid = "02:00:00:00:00:00",
                    frequency = 2462,
                    ipAddress = "192.0.2.44",
                    wifiStandard = "Wi-Fi 4 (fixture)",
                    band = "2.4 GHz",
                    channel = 6,
                    signalLevel = 1,
                    rssiHistory = (wifiState.rssiHistory + com.frerox.toolz.data.developer.SpoofSim.rssi(SystemClock.elapsedRealtime())).takeLast(60),
                    isConnected = true,
                ),
                pingSamples = (pingSamples + com.frerox.toolz.data.network.PingSample(now, com.frerox.toolz.data.developer.SpoofSim.pingMs(SystemClock.elapsedRealtime(), p))).takeLast(60),
                vpnStatus = com.frerox.toolz.data.network.VpnStatus.CONNECTED,
                publicIpInfo = com.frerox.toolz.data.network.PublicIpInfo(
                    ip = "192.0.2.44", isp = "Fixture ISP (sandbox)",
                    city = "Fixture City", country = "Fixtureland", asn = "AS64500 (fixture)",
                ),
                networkHealthScore = 4,
                isRefreshingDns = false,
                isRefreshingPublicIp = false,
                isScanningDevices = false,
                isScanningPorts = false,
            )
        }
        android.util.Log.w("DevSpoof", "Network sandbox active — monitors frozen, ssid=${p.networkSsid}")
    }

    fun dnsProviders(): List<DnsProvider> = dnsEngine.providerLibrary()

    fun refreshSuite() {
        if (blockedBySpoof("refreshSuite")) { emitSpoofNet(); return }
        refreshDns()
        fetchPublicIp()
        viewModelScope.launch { refreshPrivilegedSnapshot(forceRebind = true) }
        runTraceRoute()
    }

    fun refreshDns(includeCustom: DnsProvider? = null) {
        if (blockedBySpoof("dns benchmark")) return
        dnsJob?.cancel()
        dnsJob = viewModelScope.launch {
            updateState { copy(isRefreshingDns = true) }
            appendLog("> dns benchmark: top providers")
            val providers = buildList {
                addAll(dnsEngine.providerLibrary())
                if (includeCustom != null) add(0, includeCustom)
            }
            val results = dnsEngine.benchmarkTopProviders(providers.distinctBy { it.id }, limit = 10)
            val recommendation = dnsEngine.buildRecommendation(results)
            updateState {
                copy(
                    isRefreshingDns = false,
                    dnsResults = results,
                    dnsRecommendation = recommendation
                )
            }
        }
    }

    fun benchmarkCustomDns(
        label: String,
        primaryAddress: String,
        secondaryAddress: String?,
        hostname: String?
    ) {
        if (blockedBySpoof("benchmark")) return
        val customProvider = dnsEngine.customProvider(
            label = label.ifBlank { "Custom DNS" },
            addresses = listOfNotNull(primaryAddress, secondaryAddress),
            hostname = hostname
        )
        refreshDns(includeCustom = customProvider)
    }

    fun applyDnsProvider(provider: DnsProvider) {
        if (blockedBySpoof("apply private DNS")) return
        viewModelScope.launch {
            if (!ensurePrivilegedAccess("Shizuku access is required to apply Private DNS.")) {
                return@launch
            }
            if (blockedBySpoof("apply private DNS")) return@launch
            if (provider.hostname.isNullOrBlank()) {
                emitEvent("This provider needs a Private DNS hostname for one-tap apply.")
                return@launch
            }
            val safe = provider.hostname.replace("'",""); appendLog("> settings put global private_dns_spec $safe")
            val summary = privilegedNetworkManager.setPrivateDns(provider.hostname)
            val cache = privilegedNetworkManager.flushDnsCache()
            updateState {
                copy(
                    privateDnsMode = "Provider hostname",
                    privateDnsHost = provider.hostname,
                    cacheAnalytics = cache
                )
            }
            emitEvent(summary)
            refreshPrivilegedSnapshot()
        }
    }

    fun applyCustomPrivateDns(hostname: String) {
        if (blockedBySpoof("apply custom private DNS")) return
        viewModelScope.launch {
            if (!ensurePrivilegedAccess("Shizuku access is required to apply a custom Private DNS hostname.")) {
                return@launch
            }
            if (blockedBySpoof("apply custom private DNS")) return@launch
            if (hostname.isBlank()) {
                emitEvent("Private DNS hostname cannot be empty.")
                return@launch
            }
            val safeH = hostname.replace("'",""); appendLog("> settings put global private_dns_spec $safeH")
            val summary = privilegedNetworkManager.setPrivateDns(hostname)
            val cache = privilegedNetworkManager.flushDnsCache()
            updateState {
                copy(
                    privateDnsMode = "Custom hostname",
                    privateDnsHost = hostname,
                    cacheAnalytics = cache
                )
            }
            emitEvent(summary)
            refreshPrivilegedSnapshot()
        }
    }

    fun resetPrivateDns() {
        if (blockedBySpoof("reset private DNS")) return
        viewModelScope.launch {
            if (!ensurePrivilegedAccess("Shizuku access is required to reset Private DNS.")) {
                return@launch
            }
            if (blockedBySpoof("reset private DNS")) return@launch
            appendLog("> settings put global private_dns_mode opportunistic")
            val summary = privilegedNetworkManager.setPrivateDns(null)
            updateState { copy(privateDnsMode = "Automatic", privateDnsHost = "") }
            emitEvent(summary)
            refreshPrivilegedSnapshot()
        }
    }

    fun flushDnsCache() {
        if (blockedBySpoof("flush DNS cache")) return
        viewModelScope.launch {
            if (!ensurePrivilegedAccess("Shizuku access is required to flush the system DNS cache.")) {
                return@launch
            }
            if (blockedBySpoof("flush DNS cache")) return@launch
            appendLog("> cmd network dns_cache_clear")
            val analytics = privilegedNetworkManager.flushDnsCache()
            updateState { copy(cacheAnalytics = analytics) }
            emitEvent("DNS cache flushed.")
            refreshPrivilegedSnapshot()
        }
    }

    fun fetchPublicIp() {
        if (blockedBySpoof("public-ip fetch")) return
        publicIpJob = viewModelScope.launch {
            updateState { copy(isRefreshingPublicIp = true) }
            // P4 fix: public IP was “not working” — now 4 fallbacks, text fallback, timeout 5s, robust parsing
            val apis = listOf(
                "https://api.ipify.org?format=json",
                "https://ipapi.co/json/",
                "https://ipinfo.io/json",
                "https://ifconfig.me/ip" // text fallback
            )
            var resolved: PublicIpInfo? = null
            for (apiUrl in apis) {
                resolved = runCatching {
                    withContext(Dispatchers.IO) {
                        val conn = (URL(apiUrl).openConnection() as java.net.HttpURLConnection).apply {
                            connectTimeout = 5000; readTimeout = 5000; setRequestProperty("User-Agent","Toolz/2.0"); setRequestProperty("Accept","application/json, text/plain")
                        }
                        if (conn.responseCode !in 200..299) return@withContext null
                        val text = conn.inputStream.bufferedReader().readText().trim()
                        if (text.startsWith("{")) parsePublicIp(text)
                        else if (text.matches(Regex("\\d+\\.\\d+\\.\\d+\\.\\d+.*"))) PublicIpInfo(ip = text.lineSequence().first().trim(), isp = "via ifconfig.me")
                        else null
                    }
                }.getOrNull()
                if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.NETWORK)) break
                if (resolved != null && resolved.ip != "Unknown" && resolved.ip != "Check Internet") break
            }
            if (resolved == null) {
                appendLog("PUBLIC_IP: All IP APIs failed — check Internet")
                emitEvent("Public IP unavailable — check Internet and retry")
            } else {
                appendLog("PUBLIC_IP: Resolved ${resolved.ip} via ${resolved.isp}")
            }
            if (!gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.NETWORK)) {
                updateState { copy(publicIpInfo = resolved ?: PublicIpInfo(ip = "Unavailable", isp = "Tap refresh to retry"), isRefreshingPublicIp = false) }
            }
        }
    }

    /** MACs seen on previous scans → powers "new device joined" detection. */
    private var previouslySeenMacs: Set<String> = emptySet()

    fun scanSubnet() {
        if (blockedBySpoof("subnet scan")) return
        deviceScanJob?.cancel()
        deviceScanJob = viewModelScope.launch {
            val gateway = uiState.value.wifiState.gateway
            if (gateway == "0.0.0.0") {
                emitEvent("Connect to Wi-Fi before scanning the subnet.")
                return@launch
            }
            updateState { copy(isScanningDevices = true, scannedDevices = emptyList(), newDeviceIps = emptySet(), topology = NetworkTopology()) }
            appendLog("> subnet scan: $gateway/24")
            val knownDevices = linkedMapOf<String, NetworkDevice>()
            val freshIps = mutableSetOf<String>()
            networkScanner.scanSubnetDelta(gateway).collect { device ->
                // P4 delta detection: flag devices whose MAC we never saw in prior scans
                if (device.mac != "Unknown" && previouslySeenMacs.isNotEmpty() && device.mac !in previouslySeenMacs) {
                    appendLog("DISCOVERY · New device joined: ${device.hostname.ifBlank { device.ip }} (${device.vendor})")
                    emitEvent("New device: ${device.hostname.ifBlank { device.ip }} · ${device.vendor}")
                    freshIps += device.ip
                }
                knownDevices[device.ip] = device
                val merged = knownDevices.values.sortedWith(
                    compareByDescending<NetworkDevice> { it.isGateway }.thenBy { it.ip }
                )
                updateState {
                    copy(
                        scannedDevices = merged,
                        topology = buildTopology(merged)
                    )
                }
            }

            // P4: passive mDNS sweep enriches labels for discovered hosts
            runCatching {
                networkScanner.mdnsDiscover().forEach { (ip, label) ->
                    knownDevices[ip]?.let { dev ->
                        knownDevices[ip] = dev.copy(
                            hostname = if (dev.hostname == "Unknown") label.substringBefore(" (") else dev.hostname,
                            typeLabel = label.substringAfter(" (").removeSuffix(")").ifBlank { dev.typeLabel }
                        )
                        appendLog("mDNS · $ip → $label")
                    } ?: run {
                        // host not found by ICMP but visible via mDNS — add it anyway
                        knownDevices[ip] = NetworkDevice(ip = ip, hostname = label.substringBefore(" ("), typeLabel = label)
                        appendLog("mDNS · host added: $ip → $label")
                    }
                }
            }
            previouslySeenMacs = knownDevices.values.mapNotNull { d -> d.mac.takeIf { it != "Unknown" } }.toSet()

            val mergedFinal = knownDevices.values.sortedWith(
                compareByDescending<NetworkDevice> { it.isGateway }.thenBy { it.ip }
            )
            updateState {
                copy(
                    scannedDevices = mergedFinal,
                    newDeviceIps = freshIps.toSet(),
                    topology = buildTopology(mergedFinal),
                    isScanningDevices = false
                )
            }
        }
    }

    fun scanGatewayPorts() {
        if (blockedBySpoof("gateway port scan")) return
        viewModelScope.launch {
            val gateway = uiState.value.wifiState.gateway
            if (gateway == "0.0.0.0") {
                emitEvent("Gateway unavailable.")
                return@launch
            }
            updateState { copy(isScanningPorts = true) }
            appendLog("> port scan: $gateway")
            val ports = networkScanner.scanPorts(gateway)
            if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.NETWORK)) {
                updateState { copy(isScanningPorts = false) }
                return@launch
            }
            updateState { copy(scannedPorts = ports, isScanningPorts = false) }
        }
    }

    /** Per-host port scan from the mesh device sheet. */
    private val _hostPortResults = MutableStateFlow<Map<String, List<com.frerox.toolz.data.network.ScannedPort>>>(emptyMap())
    val hostPortResults: kotlinx.coroutines.flow.StateFlow<Map<String, List<com.frerox.toolz.data.network.ScannedPort>>> = _hostPortResults.asStateFlow()
    private val _hostPortScanning = MutableStateFlow<Set<String>>(emptySet())
    val hostPortScanning: kotlinx.coroutines.flow.StateFlow<Set<String>> = _hostPortScanning.asStateFlow()

    fun scanPortsForHost(ip: String) {
        if (blockedBySpoof("port scan")) return
        if (_hostPortScanning.value.contains(ip)) return
        viewModelScope.launch {
            _hostPortScanning.update { it + ip }
            appendLog("> port scan: $ip")
            val ports = networkScanner.scanPorts(ip)
            if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.NETWORK)) {
                _hostPortScanning.update { it - ip }
                return@launch
            }
            _hostPortResults.update { it + (ip to ports) }
            _hostPortScanning.update { it - ip }
            val openCount = ports.count { it.isOpen }
            emitEvent("$ip: $openCount open port${if (openCount == 1) "" else "s"}")
        }
    }

    /** P9 WoL — fire magic packet, surface result */
    fun wakeHost(mac: String, ip: String) {
        if (blockedBySpoof("wake-on-lan")) return
        viewModelScope.launch {
            if (mac == "Unknown") { emitEvent("No MAC — scan again to learn address."); return@launch }
            if (blockedBySpoof("wake-on-lan")) return@launch
            appendLog("> WoL $mac → $ip:9")
            val ok = networkScanner.wakeOnLan(mac, ip.substringBeforeLast(".") + ".255")
                || networkScanner.wakeOnLan(mac)
            emitEvent(if (ok) "Magic packet sent to $mac" else "WoL failed — check MAC")
        }
    }

    fun runSpeedTest() {
        if (blockedBySpoof("speed test")) return
        speedJob = viewModelScope.launch {
            updateState {
                copy(
                    speedTestResult = SpeedTestResult(
                        isRunning = true,
                        phaseLabel = "Downloading test payload"
                    )
                )
            }
            try {
                speedTestEngine.runDownloadTest().collect { (progress, speed) ->
                    updateState {
                        copy(
                            speedTestResult = SpeedTestResult(
                                downloadSpeedMbps = speed,
                                isRunning = true,
                                progress = progress,
                                phaseLabel = if (progress < 1f) "Measuring throughput" else "Finalizing"
                            )
                        )
                    }
                }
                updateState {
                    copy(
                        speedTestResult = speedTestResult.copy(
                            isRunning = false,
                            progress = 1f,
                            phaseLabel = "Complete"
                        )
                    )
                }
            } catch (error: Exception) {
                updateState {
                    copy(
                        speedTestResult = SpeedTestResult(
                            isRunning = false,
                            error = error.message ?: "Speed test failed.",
                            phaseLabel = "Failed"
                        )
                    )
                }
            }
        }
    }

    fun toggleMobileData(enabled: Boolean) {
        if (blockedBySpoof("toggle mobile data")) return
        viewModelScope.launch {
            if (!ensurePrivilegedAccess("Shizuku access is required to toggle mobile data.")) {
                return@launch
            }
            if (blockedBySpoof("toggle mobile data")) return@launch
            appendLog("> svc data ${if (enabled) "enable" else "disable"}")
            val summary = privilegedNetworkManager.toggleMobileData(enabled)
            updateState { copy(isDataEnabled = enabled) }
            emitEvent(summary)
            refreshPrivilegedSnapshot()
        }
    }

    private var traceJob: Job? = null
    fun runTraceRoute(target: String = "1.1.1.1") {
        if (blockedBySpoof("traceroute")) return
        val safeTarget = target.trim().takeIf { Regex("^[0-9A-Za-z._-]+$").matches(it) } ?: "1.1.1.1"
        traceJob?.cancel()
        traceJob = viewModelScope.launch {
            if (!ensurePrivilegedAccess("Shizuku access is required to run traceroute.")) {
                return@launch
            }
            if (blockedBySpoof("traceroute")) return@launch
            updateState { copy(traceHops = emptyList()) }
            var count = 0
            privilegedNetworkManager.traceRouteStreaming(safeTarget).collect { hop ->
                updateState { copy(traceHops = traceHops + hop) }
                count++
                if (hop.ip == safeTarget) {
                    appendLog("TRACE · reached $safeTarget in $count hops")
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                }
            }
            if (count == 0) emitEvent("No hops responded — check Shizuku and target.")
        }
    }

    fun verifyPrivilegedAccess() {
        if (blockedBySpoof("verify Shizuku access")) return
        viewModelScope.launch {
            refreshPrivilegedSnapshot(forceRebind = true)
            if (uiState.value.privilegedState.isServiceReady) {
                emitEvent("Shizuku verified and ready.")
            } else {
                emitEvent("Shizuku is still unavailable. Start the service in the Shizuku app, then try again.")
            }
        }
    }

    private fun observeWifi() {
        viewModelScope.launch {
            networkMonitor.observeWifiInfo().collect { wifi ->
                // DEV-SPOOF: real wifi must not overwrite the fixture.
                if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.NETWORK)) return@collect
                val history = (_uiState.value.wifiState.rssiHistory + wifi.rssi).takeLast(60)
                updateState {
                    copy(
                        wifiState = wifi.copy(rssiHistory = history),
                        topology = buildTopology(scannedDevices, wifi.ssid)
                    )
                }
                updateHealthScore()
            }
        }
    }

    private fun startPrivilegedStateMonitor() {
        viewModelScope.launch {
            while (isActive) {
                if (!screenActive) { delay(5_000); continue }
                refreshPrivilegedSnapshot()
                delay(3_500)
            }
        }
    }

    private fun startTelemetryRefresh() {
        viewModelScope.launch {
            while (isActive) {
                if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.NETWORK)) {
                    delay(if (performanceMode.value) 15_000 else 8_000)
                    continue
                }
                refreshPrivilegedSnapshot()
                if (uiState.value.privilegedState.isServiceReady) {
                    supervisorScope {
                        val cacheDeferred = async { privilegedNetworkManager.readDnsCacheAnalytics() }
                        val ipDeferred = async { privilegedNetworkManager.readIpAudit() }
                        val cellDeferred = async { privilegedNetworkManager.readCellularAudit() }
                        val procDeferred = async { privilegedNetworkManager.readProcessUsage() }
                        val dnsConfigDeferred = async { privilegedNetworkManager.readPrivateDnsConfig() }

                        val cache = cacheDeferred.await()
                        val ipAudit = ipDeferred.await()
                        val cellular = cellDeferred.await()
                        val processes = procDeferred.await()
                        val dnsConfig = dnsConfigDeferred.await()

                        updateState {
                            copy(
                                cacheAnalytics = cache,
                                ipAudit = ipAudit,
                                cellularAudit = cellular,
                                // keep the switch truthful once the system tells us the real state
                                isDataEnabled = cellular.mobileDataEnabled ?: isDataEnabled,
                                activeProcesses = processes,
                                privateDnsMode = dnsConfig.first.replaceFirstChar(Char::titlecase),
                                privateDnsHost = dnsConfig.second
                            )
                        }
                    }
                }
                delay(if (performanceMode.value) 15_000 else 8_000)
            }
        }
    }

    private fun startPingMonitor() {
        viewModelScope.launch {
            while (isActive) {
                if (!screenActive) { delay(4_000); continue }
                // DEV-SPOOF: no ICMP while sandboxed — append the slider fixture.
                if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.NETWORK)) {
                    val p = gate.params.value
                    val history = (uiState.value.pingSamples + com.frerox.toolz.data.network.PingSample(System.currentTimeMillis(), com.frerox.toolz.data.developer.SpoofSim.pingMs(SystemClock.elapsedRealtime(), p))).takeLast(60)
                    updateState { copy(pingSamples = history, stabilityInfo = buildStability(history)) }
                    delay(1_000)
                    continue
                }
                val gateway = uiState.value.wifiState.gateway
                if (gateway != "0.0.0.0") {
                    val latency = measurePing(gateway)
                    val history = (uiState.value.pingSamples + PingSample(System.currentTimeMillis(), latency)).takeLast(60)
                    val stability = buildStability(history)
                    updateState {
                        copy(
                            pingSamples = history,
                            stabilityInfo = stability
                        )
                    }
                    updateHealthScore()
                }
                delay(1_000)
            }
        }
    }

    private suspend fun refreshPrivilegedSnapshot(forceRebind: Boolean = false) {
        // No Shizuku binder work (and no real-state overwrite) while sandboxed.
        if (gate.sandboxed(com.frerox.toolz.data.developer.DevToolId.NETWORK)) return
        val state = privilegedNetworkManager.refreshState(
            lastSummary = uiState.value.privilegedState.lastCommandSummary,
            forceRebind = forceRebind
        )
        updateState { copy(privilegedState = state) }
    }

    private suspend fun measurePing(host: String): Long? = withContext(Dispatchers.IO) {
        if (host == "0.0.0.0" || host.isBlank()) return@withContext null
        runCatching {
            val address = InetAddress.getByName(host)
            var reachable = false
            val elapsed = measureTimeMillis { reachable = address.isReachable(650) }
            if (reachable) elapsed.coerceAtLeast(1L) else null
        }.getOrNull()
    }

    private fun buildStability(samples: List<PingSample>): StabilityInfo {
        val recent = samples.takeLast(12)
        val latencies = recent.mapNotNull { it.latencyMs }
        if (recent.isEmpty() || latencies.isEmpty()) {
            return StabilityInfo(isTesting = true, samplesCollected = recent.size)
        }
        val average = latencies.average().toLong()
        val jitter = if (latencies.size > 1) {
            latencies.zipWithNext { a, b -> abs(a - b) }.average().toLong()
        } else {
            0L
        }
        val losses = recent.count { it.latencyMs == null }
        val packetLoss = (losses / recent.size.toFloat()) * 100f
        val score = calculateNetworkScore(average, jitter, packetLoss)
        return StabilityInfo(
            target = "Gateway",
            avgLatency = average,
            jitter = jitter,
            packetLoss = packetLoss,
            isTesting = false,
            score = score,
            samplesCollected = recent.size
        )
    }

    // P1 single source: delegate to HealthEngine (was duplicate formula)
    private fun calculateNetworkScore(
        latency: Long,
        jitter: Long,
        packetLoss: Float
    ): Int {
        // HealthEngine is 0-100 weighted; map old gateway-centric latency+jitter+loss to HealthEngine via StabilityMetrics adaptation
        val fakeStability = com.frerox.toolz.data.network.StabilityMetrics(
            gatewayPingMs = latency,
            jitterMs = jitter.toDouble(),
            packetLossRate = packetLoss / 100.0,
            history = emptyList()
        )
        // rssi not relevant for gateway-only score — use -55 as healthy baseline
        return healthEngine.calculate(rssi = -55, stability = fakeStability).score
    }

    private fun updateHealthScore() {
        val wifi = uiState.value.wifiState
        val stability = uiState.value.stabilityInfo
        // Map StabilityInfo → StabilityMetrics for single HealthEngine
        val metrics = com.frerox.toolz.data.network.StabilityMetrics(
            gatewayPingMs = stability.avgLatency.takeIf { it > 0 },
            dnsPingMs = null,
            publicPingMs = null,
            jitterMs = stability.jitter.toDouble(),
            packetLossRate = stability.packetLoss / 100.0,
            history = emptyList()
        )
        val bd = healthEngine.calculate(rssi = wifi.rssi, stability = metrics)
        updateState { copy(networkHealthScore = bd.score) }
    }

    private fun buildTopology(
        devices: List<NetworkDevice>,
        networkLabel: String = uiState.value.wifiState.ssid
    ): NetworkTopology {
        val nodes = mutableListOf(
            TopologyNode(
                id = "phone",
                label = "Phone",
                detail = networkLabel.ifBlank { "Client" },
                tier = 0,
                xBias = 0.5f,
                yBias = 0.16f,
                isPrimary = true
            )
        )
        val edges = mutableListOf<TopologyEdge>()
        val gateway = devices.firstOrNull { it.isGateway }
        if (gateway != null) {
            nodes += TopologyNode(
                id = gateway.ip,
                label = "Gateway",
                detail = gateway.ip,
                tier = 1,
                xBias = 0.5f,
                yBias = 0.44f,
                isPrimary = true
            )
            edges += TopologyEdge("phone", gateway.ip, strength = 1f)
        }
        devices.filterNot { it.isGateway }.take(6).forEachIndexed { index, device ->
            val spread = listOf(0.14f, 0.32f, 0.50f, 0.68f, 0.86f, 0.24f)
            nodes += TopologyNode(
                id = device.ip,
                label = device.hostname.ifBlank { device.typeLabel },
                detail = device.ip,
                tier = 2,
                xBias = spread.getOrElse(index) { 0.5f },
                yBias = if (index < 3) 0.74f else 0.86f
            )
            edges += TopologyEdge(gateway?.ip ?: "phone", device.ip, strength = 0.72f)
        }
        return NetworkTopology(nodes = nodes, edges = edges)
    }

    private fun parsePublicIp(payload: String): PublicIpInfo {
        val json = JSONObject(payload)
        return PublicIpInfo(
            ip = json.optString("ip", json.optString("query", "Unknown")),
            isp = json.optString("org", json.optString("asn_org", "Unknown")),
            city = json.optString("city", "Unknown"),
            country = json.optString("country_name", json.optString("country", "Unknown")),
            asn = json.optString("asn", json.optString("org", "Unknown"))
        )
    }

    private fun updateState(transform: NetworkPowerUiState.() -> NetworkPowerUiState) {
        _uiState.value = _uiState.value.transform()
    }

    private fun appendLog(message: String) {
        _terminalLogs.value = (_terminalLogs.value + message).takeLast(120)
    }

    private suspend fun emitEvent(message: String) {
        _events.emit(message)
    }

    private suspend fun ensurePrivilegedAccess(message: String): Boolean {
        refreshPrivilegedSnapshot(forceRebind = true)
        val ready = uiState.value.privilegedState.isAuthorized && uiState.value.privilegedState.isServiceReady
        if (!ready) {
            emitEvent(message)
        }
        return ready
    }
}
