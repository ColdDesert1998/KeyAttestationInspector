package dev.keyinspector.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.keyinspector.attestation.AttestationManager
import dev.keyinspector.certificate.CertificateExporter
import dev.keyinspector.certificate.CertificateInspector
import dev.keyinspector.model.CertificateInfo
import dev.keyinspector.verify.GoogleStatusClient
import dev.keyinspector.verify.LibraryVerifier
import dev.keyinspector.verify.LocalChainValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.cert.X509Certificate

data class InspectorState(
    val busy: Boolean = false,
    val message: String = "Ready. Generate a fresh attestation or import a certificate bundle.",
    val certificates: List<CertificateInfo> = emptyList(),
    val chain: List<X509Certificate> = emptyList(),
    val challenge: ByteArray = byteArrayOf(),
    val deviceApi: Int = android.os.Build.VERSION.SDK_INT,
    val localReport: String = "",
    val googleReport: String = "",
    val libraryReport: String = ""
)

class InspectorViewModel(app: Application) : AndroidViewModel(app) {
    var state = androidx.compose.runtime.mutableStateOf(InspectorState())
        private set

    fun capture() {
        if (state.value.busy) return
        state.value = state.value.copy(busy = true, message = "Generating attestation key…")
        viewModelScope.launch {
            try {
                val capture = withContext(Dispatchers.IO) { AttestationManager().capture() }
                val infos = CertificateInspector.inspect(capture.chain)
                state.value = state.value.copy(
                    busy = false,
                    message = "Retrieved ${capture.chain.size} X.509 certificate(s).",
                    certificates = infos,
                    chain = capture.chain,
                    challenge = capture.challenge,
                    deviceApi = capture.deviceApi,
                    localReport = LocalChainValidator.validate(capture.chain).let {
                        (it.signatureLinks + it.timeValidity + it.chainOrder).joinToString("\n")
                    },
                    googleReport = "",
                    libraryReport = ""
                )
            } catch (e: Exception) {
                state.value = state.value.copy(
                    busy = false,
                    message = "Attestation failed: ${e.message ?: e.javaClass.simpleName}"
                )
            }
        }
    }

    fun importBytes(bytes: ByteArray) {
        viewModelScope.launch {
            try {
                val certs = withContext(Dispatchers.IO) { CertificateInspector.parseAll(bytes) }
                require(certs.isNotEmpty()) { "No X.509 certificates found" }
                state.value = state.value.copy(
                    certificates = CertificateInspector.inspect(certs),
                    chain = certs,
                    challenge = byteArrayOf(),
                    message = "Imported ${certs.size} certificate(s). Imported certificates have no locally known challenge."
                )
            } catch (e: Exception) {
                state.value = state.value.copy(message = "Import failed: ${e.message}")
            }
        }
    }

    fun verifyOnline() {
        val current = state.value
        if (current.chain.isEmpty() || current.busy) return
        state.value = current.copy(busy = true, message = "Checking Google revocation status…")
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) { GoogleStatusClient.check(current.chain) }
            val library = if (current.challenge.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    LibraryVerifier.verify(current.chain, current.challenge)
                }
            } else {
                "Skipped upstream verifier: imported chain has no expected challenge."
            }
            state.value = state.value.copy(
                busy = false,
                message = "Online checks completed. Review each result; inconclusive is not a pass.",
                googleReport = "${status.message}\nReachable: ${status.reachable}\nRevoked: ${status.revoked ?: "UNKNOWN"}",
                libraryReport = library
            )
        }
    }

    fun exportBytes(kind: String, index: Int): ByteArray? {
        val current = state.value
        val cert = current.chain.getOrNull(index) ?: return null
        return when (kind) {
            "PEM" -> CertificateExporter.pem(cert)
            "DER" -> CertificateExporter.der(cert)
            "JSON" -> CertificateExporter.json(
                current.certificates, current.deviceApi,
                current.challenge.joinToString("") { "%02x".format(it) }
            )
            "PEM_BUNDLE" -> CertificateExporter.pemBundle(current.chain)
            else -> null
        }
    }

    fun exportReport(): ByteArray? {
        val current = state.value
        if (current.chain.isEmpty()) return null
        return CertificateExporter.json(
            current.certificates, current.deviceApi,
            current.challenge.joinToString("") { "%02x".format(it) }
        )
    }
}
