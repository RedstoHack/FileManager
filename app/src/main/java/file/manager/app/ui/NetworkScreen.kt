package file.manager.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import file.manager.app.AppViewModel
import file.manager.app.Connection
import file.manager.app.Host
import file.manager.app.Protocol
import file.manager.app.R
import file.manager.app.Screen
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkScreen(vm: AppViewModel) {
    BackHandler { vm.screen = Screen.BROWSER }
    LaunchedEffect(Unit) {
        if (!vm.lan.done && !vm.lan.scanning) vm.startScan()
    }
    val lan = vm.lan
    val saved by vm.connRepo.list.collectAsState()
    val computers = saved.filter { it.protocol == Protocol.SMB }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.local_network)) },
            navigationIcon = {
                IconButton(onClick = { vm.screen = Screen.BROWSER }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            actions = {
                IconButton(onClick = { if (lan.scanning) vm.stopScan() else vm.startScan() }) {
                    Icon(
                        if (lan.scanning) Icons.Filled.Close else Icons.Filled.Refresh,
                        contentDescription = stringResource(if (lan.scanning) R.string.stop else R.string.scan),
                    )
                }
                IconButton(onClick = { vm.newConnection(null, listOf(Protocol.SMB)) }) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.add_computer))
                }
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(containerColor = panelColor(), scrolledContainerColor = panelColor()),
        )
        if (lan.scanning) {
            LinearProgressIndicator(progress = { lan.progress }, modifier = Modifier.fillMaxWidth())
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 720.dp).fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (computers.isNotEmpty()) {
                    item(key = "saved-title") {
                        Text(
                            stringResource(R.string.saved_computers),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(computers, key = { "saved-" + it.id }) { c ->
                        ServerCard(c, onOpen = { vm.connect(c) }, onEdit = { vm.editConnection(c) })
                    }
                }
                item(key = "found-title") {
                    Text(
                        stringResource(R.string.found_devices),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (lan.hosts.isEmpty()) {
                    item(key = "found-status") {
                        val msg = when {
                            lan.error != null -> stringResource(lan.error)
                            lan.scanning -> stringResource(R.string.scanning)
                            else -> stringResource(R.string.no_hosts)
                        }
                        Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    item(key = "found-hint") {
                        Text(
                            stringResource(R.string.host_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(lan.hosts, key = { "host-" + it.ip }) { h ->
                        HostCard(
                            host = h,
                            saved = saved.any { it.host == h.ip },
                            onOpen = { vm.openHost(h) },
                            onPick = { c -> vm.newConnection(c, listOf(c.protocol)) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HostCard(host: Host, saved: Boolean, onOpen: () -> Unit, onPick: (Connection) -> Unit) {
    val container = if (LocalBackdrop.current) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val cardShape = RoundedCornerShape(16.dp)
    Card(
        colors = CardDefaults.cardColors(containerColor = container),
        shape = cardShape,
        modifier = Modifier
            .fillMaxWidth()
            .tvFocus(cardShape)
            .clickable(onClick = onOpen),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Computer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(host.name ?: host.ip, style = MaterialTheme.typography.titleMedium)
                    if (saved) {
                        Text(
                            stringResource(R.string.saved_tap_to_open),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (host.name != null) {
                        Text(
                            host.ip,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val protocols = buildList {
                    if (host.smb) add(Protocol.SMB)
                    if (host.sftp) add(Protocol.SFTP)
                    if (host.ftp) add(Protocol.FTP)
                }
                protocols.forEach { p ->
                    AssistChip(
                        onClick = {
                            onPick(
                                Connection(
                                    id = UUID.randomUUID().toString(),
                                    name = host.name ?: host.ip,
                                    protocol = p,
                                    host = host.ip,
                                    port = p.defaultPort,
                                ),
                            )
                        },
                        label = { Text(p.label) },
                        modifier = Modifier.tvFocus(RoundedCornerShape(8.dp)),
                    )
                }
            }
        }
    }
}
