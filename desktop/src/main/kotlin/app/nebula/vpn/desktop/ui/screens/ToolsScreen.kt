package app.nebula.vpn.desktop.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nebula.vpn.core.clash.ActiveConnection
import app.nebula.vpn.core.windows.SingBoxBinaryVerifier
import app.nebula.vpn.desktop.i18n.DesktopStrings
import app.nebula.vpn.desktop.state.DesktopAppState
import app.nebula.vpn.desktop.theme.LocalDesktopSurfaceTokens
import app.nebula.vpn.desktop.ui.components.NebulaBadge
import app.nebula.vpn.desktop.ui.components.NebulaCard
import app.nebula.vpn.desktop.ui.components.NebulaChoiceChip
import app.nebula.vpn.desktop.ui.components.NebulaSegmentedTabs
import app.nebula.vpn.desktop.ui.components.NebulaTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

data class DoctorItem(
    val title: String,
    val details: String,
    val isSuccess: Boolean,
    val isPending: Boolean = false
)

@Composable
fun ToolsScreen(state: DesktopAppState) {
    val lang = state.currentLanguage
    val tokens = LocalDesktopSurfaceTokens.current
    val connState by state.connectionState.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) }
    var isRunningDoctor by remember { mutableStateOf(false) }
    var doctorReportStatus by remember { mutableStateOf<String?>(null) }
    val doctorResults = remember { mutableStateListOf<DoctorItem>() }

    var connectionFilter by remember { mutableStateOf("") }
    var logSearch by remember { mutableStateOf("") }
    var logSeverity by remember { mutableStateOf("ALL") } // ALL, INFO, WARN, ERROR

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = DesktopStrings.get("nav_tools", lang),
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        NebulaSegmentedTabs(
            tabs = listOf(
                DesktopStrings.get("doctor_title", lang),
                "${DesktopStrings.get("connections_title", lang)} (${state.activeConnections.size})",
                DesktopStrings.get("logs_title", lang)
            ),
            selectedIndex = selectedTab,
            onSelect = { idx ->
                selectedTab = idx
                if (idx == 1) state.refreshConnections()
            },
            modifier = Modifier.fillMaxWidth()
        )

        when (selectedTab) {
            // =========================================================
            // TAB 0: CONNECTION DOCTOR
            // =========================================================
            0 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            isRunningDoctor = true
                            doctorReportStatus = null
                            doctorResults.clear()
                            scope.launch {
                                runDoctorDiagnostics(state, doctorResults)
                                isRunningDoctor = false
                            }
                        },
                        enabled = !isRunningDoctor,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (isRunningDoctor) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(DesktopStrings.get("doctor_running", lang), fontSize = 12.5.sp)
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(DesktopStrings.get("doctor_run_tests", lang), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val port = state.mixedInboundPort
                                val cmd = "\$env:HTTP_PROXY=\"http://127.0.0.1:$port\"; \$env:HTTPS_PROXY=\"http://127.0.0.1:$port\""
                                Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(cmd), null)
                                doctorReportStatus = DesktopStrings.get("copied_to_clipboard", lang)
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(DesktopStrings.get("copy_terminal_proxy", lang), fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = {
                                val report = buildDoctorReport(state, doctorResults)
                                Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(report), null)
                                doctorReportStatus = DesktopStrings.get("doctor_report_copied", lang)
                            },
                            enabled = doctorResults.isNotEmpty(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(DesktopStrings.get("doctor_copy_report", lang), fontSize = 12.5.sp)
                        }
                    }
                }

                if (doctorReportStatus != null) {
                    Text(doctorReportStatus!!, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp)
                }

                if (doctorResults.isEmpty() && !isRunningDoctor) {
                    NebulaCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = DesktopStrings.get("doctor_empty", lang),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(doctorResults) { item ->
                            DoctorItemCard(item)
                        }
                    }
                }
            }

            // =========================================================
            // TAB 1: LIVE CONNECTIONS INSPECTOR
            // =========================================================
            1 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NebulaTextField(
                        value = connectionFilter,
                        onValueChange = { connectionFilter = it },
                        placeholder = DesktopStrings.get("connections_search", lang),
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { state.refreshConnections() }) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Button(
                        onClick = { state.closeAllConnections() },
                        enabled = state.activeConnections.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text(DesktopStrings.get("connections_close_all", lang), fontSize = 12.sp)
                    }
                }

                val filteredConns = state.activeConnections.filter { conn ->
                    connectionFilter.isBlank() ||
                        conn.metadata.host.contains(connectionFilter, ignoreCase = true) ||
                        conn.metadata.destinationIP.contains(connectionFilter, ignoreCase = true) ||
                        conn.metadata.processPath.contains(connectionFilter, ignoreCase = true)
                }

                if (!connState.isConnected) {
                    NebulaCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = DesktopStrings.get("connections_disconnected", lang),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                } else if (filteredConns.isEmpty()) {
                    NebulaCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = DesktopStrings.get("connections_none", lang),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredConns, key = { it.id }) { conn ->
                            ActiveConnectionCard(conn = conn) {
                                state.closeConnection(conn.id)
                            }
                        }
                    }
                }
            }

            // =========================================================
            // TAB 2: CORE LOGS
            // =========================================================
            2 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NebulaTextField(
                        value = logSearch,
                        onValueChange = { logSearch = it },
                        placeholder = DesktopStrings.get("logs_search", lang),
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val allLogs = state.controller.getRecentLogs().joinToString("\n")
                            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(allLogs), null)
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(DesktopStrings.get("logs_copy_all", lang), fontSize = 12.5.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL" to DesktopStrings.get("filter_all", lang), "INFO" to "INFO", "WARN" to "WARN", "ERROR" to "ERROR")
                        .forEach { (sev, label) ->
                            NebulaChoiceChip(
                                label = label,
                                isSelected = logSeverity == sev,
                                onClick = { logSeverity = sev }
                            )
                        }
                }

                val logs = state.controller.getRecentLogs().filter { line ->
                    val matchesSearch = logSearch.isBlank() || line.contains(logSearch, ignoreCase = true)
                    val matchesSev = when (logSeverity) {
                        "ERROR" -> line.contains("error", true) || line.contains("panic", true) || line.contains("fatal", true)
                        "WARN" -> line.contains("warn", true)
                        "INFO" -> line.contains("info", true)
                        else -> true
                    }
                    matchesSearch && matchesSev
                }

                NebulaCard(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    cornerRadius = 13.dp,
                    contentPadding = 14.dp
                ) {
                    if (logs.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = DesktopStrings.get("logs_empty", lang),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            items(logs) { line ->
                                Text(
                                    text = line,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = when {
                                        line.contains("error", true) || line.contains("panic", true) || line.contains("fatal", true) ->
                                            MaterialTheme.colorScheme.error
                                        line.contains("warn", true) -> tokens.warning
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveConnectionCard(
    conn: ActiveConnection,
    onClose: () -> Unit
) {
    NebulaCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 11.dp,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NebulaBadge(
                        text = conn.metadata.network.uppercase().ifEmpty { "TCP" },
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (conn.metadata.host.isNotEmpty()) {
                            "${conn.metadata.host}:${conn.metadata.destinationPort}"
                        } else {
                            "${conn.metadata.destinationIP}:${conn.metadata.destinationPort}"
                        },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(Modifier.height(4.dp))

                val procName = conn.metadata.processPath.substringAfterLast('\\').ifEmpty { "System" }
                Text(
                    text = "$procName • ↑ ${formatBytes(conn.upload)} • ↓ ${formatBytes(conn.download)}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DoctorItemCard(item: DoctorItem) {
    val tokens = LocalDesktopSurfaceTokens.current
    NebulaCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 12.dp,
        contentPadding = 14.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when {
                item.isPending -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                item.isSuccess -> Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = tokens.success,
                    modifier = Modifier.size(22.dp)
                )
                else -> Icon(
                    Icons.Default.Error,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(14.dp))

            Column {
                Text(
                    text = item.title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.details,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private suspend fun runDoctorDiagnostics(
    state: DesktopAppState,
    results: MutableList<DoctorItem>
) = withContext(Dispatchers.IO) {
    val binFile = state.controller.singBoxBinary
    val binVerified = SingBoxBinaryVerifier.verifySingBox(binFile)
    results.add(
        DoctorItem(
            title = "Sing-Box Executable Integrity",
            details = if (binVerified) "Verified SHA-256 (${binFile.absolutePath})" else "Binary missing or hash mismatch (${binFile.absolutePath})",
            isSuccess = binVerified
        )
    )

    val wintunFile = File(state.workingDir, "wintun.dll")
    val wintunOk = wintunFile.exists() && wintunFile.length() > 0
    results.add(
        DoctorItem(
            title = "Wintun TUN Driver",
            details = if (wintunOk) "wintun.dll present (${wintunFile.length()} bytes)" else "wintun.dll missing in ${state.workingDir.absolutePath}",
            isSuccess = wintunOk
        )
    )

    val port = state.mixedInboundPort
    val portFree = try {
        java.net.ServerSocket(port).use { true }
    } catch (_: Exception) {
        state.connectionState.value.isConnected
    }
    results.add(
        DoctorItem(
            title = "Local Inbound Port (127.0.0.1:$port)",
            details = if (portFree) "Port $port is ready for proxy traffic" else "Port $port is busy by another process",
            isSuccess = portFree
        )
    )

    val profile = state.selectedProfile.value
    if (profile == null) {
        results.add(DoctorItem("Remote Server Reachability", "No active proxy profile selected", isSuccess = false))
    } else {
        var serverOk = false
        var latencyMs = 0L
        val start = System.nanoTime()
        try {
            java.net.Socket().use { sock ->
                sock.connect(InetSocketAddress(profile.server, profile.port), 3000)
                latencyMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
                serverOk = true
            }
        } catch (_: Exception) {}

        results.add(
            DoctorItem(
                title = "Proxy Server Reachability (${profile.server}:${profile.port})",
                details = if (serverOk) "TCP handshake succeeded in ${latencyMs} ms" else "Server TCP handshake timed out or refused",
                isSuccess = serverOk
            )
        )
    }

    if (state.connectionState.value.isConnected) {
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port))
        var cpOk = false
        var cfMs = 0L
        try {
            val start = System.nanoTime()
            val conn = URL("http://cp.cloudflare.com/generate_204").openConnection(proxy) as HttpURLConnection
            conn.connectTimeout = 4000
            conn.readTimeout = 4000
            if (conn.responseCode == 204) {
                cfMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
                cpOk = true
            }
        } catch (_: Exception) {}

        results.add(
            DoctorItem(
                title = "Tunnel Data Path (Cloudflare HTTP 204)",
                details = if (cpOk) "HTTP 204 verified through tunnel in ${cfMs} ms" else "Failed to route HTTP request through local proxy",
                isSuccess = cpOk
            )
        )
    } else {
        results.add(
            DoctorItem(
                title = "Tunnel Data Path",
                details = "VPN is disconnected — connect first to verify live tunnel HTTP 204.",
                isSuccess = true
            )
        )
    }
}

private fun buildDoctorReport(state: DesktopAppState, results: List<DoctorItem>): String {
    val sb = StringBuilder()
    sb.appendLine("=== NEBULA WINDOWS 2.0.0 DIAGNOSTIC REPORT ===")
    sb.appendLine("Time: ${java.time.LocalDateTime.now()}")
    sb.appendLine("OS: ${System.getProperty("os.name")} (${System.getProperty("os.arch")})")
    sb.appendLine("Mode: ${state.connectionMode} | Strategy: ${state.autoSelectMode}")
    sb.appendLine("State: ${if (state.connectionState.value.isConnected) "Connected" else "Disconnected"}")
    sb.appendLine("\n--- CHECKS ---")
    results.forEach { r ->
        sb.appendLine("[${if (r.isSuccess) "PASS" else "FAIL"}] ${r.title}: ${r.details}")
    }
    sb.appendLine("\n--- RECENT LOGS ---")
    state.controller.getRecentLogs().takeLast(30).forEach { sb.appendLine(it) }
    return sb.toString()
}

private fun formatBytes(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024L * 1024L -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format("%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
