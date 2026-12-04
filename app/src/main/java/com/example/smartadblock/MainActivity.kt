package com.example.smartadblock

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.smartadblock.data.AdBlockDatabase
import com.example.smartadblock.data.BlockLog
import com.example.smartadblock.vpn.AdBlockVpnService
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pendingStart: (() -> Unit)? = null
    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) pendingStart?.invoke()
        pendingStart = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = AdBlockDatabase.get(this).logDao()
        setContent {
            MaterialTheme {
                SmartAdBlockScreen(
                    dao = dao,
                    onStart = {
                        val intent = VpnService.prepare(this)
                        if (intent == null) startVpn()
                        else {
                            pendingStart = { startVpn() }
                            vpnPermission.launch(intent)
                        }
                    },
                    onStop = { stopService(Intent(this, AdBlockVpnService::class.java)) }
                )
            }
        }
    }

    private fun startVpn() {
        val intent = Intent(this, AdBlockVpnService::class.java).setAction(AdBlockVpnService.ACTION_START)
        startForegroundService(intent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartAdBlockScreen(
    dao: com.example.smartadblock.data.BlockLogDao,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    var active by remember { mutableStateOf(false) }
    var blocked by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var domain by remember { mutableStateOf("") }
    var customDomains by remember { mutableStateOf(AdBlockVpnService.customBlockedDomains.toList()) }
    val logs by dao.observeLatest().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    LaunchedEffect(logs) {
        total = logs.size
        blocked = logs.count { it.blocked }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Smart AdBlock") }, actions = {
            Icon(Icons.Default.Shield, contentDescription = "Protection")
        }) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (active) "Protection activée" else "Protection désactivée", style = MaterialTheme.typography.titleLarge)
                        Text("Filtrage DNS local • Sans root")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { if (active) onStop() else onStart(); active = !active }) {
                                Text(if (active) "Désactiver" else "Activer la protection")
                            }
                            OutlinedButton(onClick = { scope.launch { dao.clearAll() } }) { Text("Effacer l'historique") }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard("Bloqués", blocked.toString(), Modifier.weight(1f))
                    StatCard("Événements", total.toString(), Modifier.weight(1f))
                }
            }
            item {
                Text("Liste de blocage personnalisée", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = domain, onValueChange = { domain = it.lowercase().trim() },
                    label = { Text("exemple.com") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = {
                    val clean = domain.removePrefix("https://").removePrefix("http://").substringBefore("/")
                    if (clean.contains(".") && !clean.contains(" ")) {
                        customDomains = (customDomains + clean).distinct()
                        AdBlockVpnService.customBlockedDomains = customDomains.toSet()
                        domain = ""
                    }
                }) { Text("Ajouter un domaine") }
                customDomains.forEach { item ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(item)
                        TextButton(onClick = {
                            customDomains = customDomains - item
                            AdBlockVpnService.customBlockedDomains = customDomains.toSet()
                        }) { Text("Retirer") }
                    }
                }
            }
            item { Text("Historique récent", style = MaterialTheme.typography.titleMedium) }
            if (logs.isEmpty()) item { Text("Aucune requête DNS enregistrée pour le moment.") }
            items(logs, key = { it.id }) { log -> LogRow(log) }
            item {
                Text(
                    "Historique illimité : les entrées ne sont pas supprimées automatiquement. Pense à les effacer manuellement pour maîtriser l'espace utilisé.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogRow(log: BlockLog) {
    ListItem(
        headlineContent = { Text(log.domain) },
        supportingContent = { Text("${if (log.blocked) "Bloqué" else "Autorisé"} • ${log.reason}") },
        trailingContent = { Text(if (log.blocked) "BLOCK" else "ALLOW", style = MaterialTheme.typography.labelSmall) }
    )
    HorizontalDivider()
}
