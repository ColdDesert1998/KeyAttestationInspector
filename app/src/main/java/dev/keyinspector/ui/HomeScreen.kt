package dev.keyinspector.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: InspectorViewModel) {
    val state by vm.state
    val context = LocalContext.current
    var exportTarget by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var statusMessage by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            // Import work is dispatched from the callback without requesting storage permission.
            kotlinx.coroutines.MainScope().launch {
                runCatching {
                    val bytes = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    }
                    vm.importBytes(bytes)
                }.onFailure { statusMessage = "Import failed: ${it.message}" }
            }
        }
    }

    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val target = exportTarget
        if (uri != null && target != null) {
            kotlinx.coroutines.MainScope().launch {
                runCatching {
                    val bytes = vm.exportBytes(target.first, target.second)
                        ?: error("No export data available")
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
                    }
                    statusMessage = "Export complete."
                }.onFailure { statusMessage = "Export failed: ${it.message}" }
            }
        }
        exportTarget = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Key Attestation Inspector") },
                actions = { Text("Android 16 ready  ", style = MaterialTheme.typography.labelSmall) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Device / capture", style = MaterialTheme.typography.titleMedium)
                        Text("Android API ${state.deviceApi} · no root required")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = vm::capture, enabled = !state.busy) {
                                Text("Generate attestation")
                            }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("*/*")) },
                                enabled = !state.busy
                            ) { Text("Import PEM / DER") }
                        }
                        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(state.message, style = MaterialTheme.typography.bodySmall)
                        if (statusMessage.isNotBlank()) Text(statusMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (state.chain.isNotEmpty()) {
                item {
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Certificate chain", style = MaterialTheme.typography.titleLarge)
                            Text("${state.chain.size} X.509 certificate(s), returned order preserved")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = vm::verifyOnline, enabled = !state.busy) {
                                    Text("Google online check")
                                }
                                OutlinedButton(onClick = {
                                    exportTarget = "JSON" to 0
                                    createLauncher.launch("attestation-report.json")
                                }) { Text("Export JSON") }
                            }
                            OutlinedButton(onClick = {
                                exportTarget = "PEM_BUNDLE" to 0
                                createLauncher.launch("certificate-chain.pem")
                            }) { Text("Export PEM bundle") }
                        }
                    }
                }
                items(state.certificates) { cert ->
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${cert.role} #${cert.index}", style = MaterialTheme.typography.titleMedium)
                                AssistChip(onClick = {}, label = { Text(cert.validity) })
                            }
                            Field("Subject", cert.subject)
                            Field("Issuer", cert.issuer)
                            Field("Serial number", cert.serialNumber)
                            Field("Not Before", cert.notBefore)
                            Field("Not After", cert.notAfter)
                            Field("SHA-256", cert.sha256)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    exportTarget = "PEM" to cert.index
                                    createLauncher.launch("certificate-${cert.index}.pem")
                                }) { Text("Export PEM") }
                                TextButton(onClick = {
                                    exportTarget = "DER" to cert.index
                                    createLauncher.launch("certificate-${cert.index}.der")
                                }) { Text("Export DER") }
                            }
                        }
                    }
                }
                if (state.localReport.isNotBlank()) item { ReportCard("Local checks", state.localReport) }
                if (state.googleReport.isNotBlank()) item { ReportCard("Google status endpoint", state.googleReport) }
                if (state.libraryReport.isNotBlank()) item { ReportCard("Google Kotlin verifier", state.libraryReport) }
            }
            item {
                Text(
                    "Scope: this app inspects the chain returned for a newly generated app-owned Keystore key. It cannot read raw Keybox.xml or query the expiry of an unrelated factory/RKP key. Android 16 launch devices use RKP. On-device validation is diagnostic only; make security decisions on a separately trusted server.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ReportCard(title: String, body: String) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall)
        }
    }
}
