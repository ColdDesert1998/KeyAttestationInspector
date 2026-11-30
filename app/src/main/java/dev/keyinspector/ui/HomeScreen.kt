package dev.keyinspector.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
            TopAppBar(title = { Text("Key Attestation Inspector") })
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
                        Text("Android API ${state.deviceApi}")
                        Button(
                            onClick = vm::capture,
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Generate attestation") }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                            enabled = !state.busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Import PEM / DER") }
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
                            Text("${state.chain.size} X.509 certificates")
                            OutlinedButton(
                                onClick = vm::verifyOnline,
                                enabled = !state.busy,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Google online check") }
                            OutlinedButton(
                                onClick = {
                                    exportTarget = "JSON" to 0
                                    createLauncher.launch("attestation-report.json")
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Export JSON") }
                            OutlinedButton(
                                onClick = {
                                    exportTarget = "PEM_BUNDLE" to 0
                                    createLauncher.launch("certificate-chain.pem")
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Export PEM bundle") }
                        }
                    }
                }
                items(state.certificates) { cert ->
                    Card {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${cert.role} #${cert.index}",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBadge(cert.validity)
                            }
                            Field("Subject", cert.subject)
                            Field("Issuer", cert.issuer)
                            Field("Serial number", cert.serialNumber)
                            Field("Not Before", cert.notBefore)
                            Field("Not After", cert.notAfter)
                            Field("SHA-256", cert.sha256)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        exportTarget = "PEM" to cert.index
                                        createLauncher.launch("certificate-${cert.index}.pem")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Export PEM") }
                                TextButton(
                                    onClick = {
                                        exportTarget = "DER" to cert.index
                                        createLauncher.launch("certificate-${cert.index}.der")
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("Export DER") }
                            }
                        }
                    }
                }
                if (state.localReport.isNotBlank()) item { ReportCard("Local checks", state.localReport) }
                if (state.googleReport.isNotBlank()) item { ReportCard("Google status endpoint", state.googleReport) }
                if (state.libraryReport.isNotBlank()) item { ReportCard("Google Kotlin verifier", state.libraryReport) }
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
private fun StatusBadge(text: String) {
    val (container, content) = when (text) {
        "VALID" -> Color(0xFF2E7D32) to Color.White
        "EXPIRED" -> Color(0xFFC62828) to Color.White
        else -> Color(0xFFF9A825) to Color(0xFF212121)
    }
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.extraSmall) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall
        )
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
