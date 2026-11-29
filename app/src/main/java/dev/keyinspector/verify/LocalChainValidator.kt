package dev.keyinspector.verify

import java.security.cert.X509Certificate

data class LocalValidation(
    val signatureLinks: List<String>,
    val timeValidity: List<String>,
    val chainOrder: String
)

object LocalChainValidator {
    fun validate(chain: List<X509Certificate>): LocalValidation {
        val links = chain.mapIndexed { index, cert ->
            if (index == chain.lastIndex) {
                "Certificate $index: issuer signature not checked (no parent supplied)"
            } else {
                val parent = chain[index + 1]
                try {
                    if (cert.issuerX500Principal != parent.subjectX500Principal) {
                        "Certificate $index: issuer/subject mismatch"
                    } else {
                        cert.verify(parent.publicKey)
                        "Certificate $index: signature OK"
                    }
                } catch (e: Exception) {
                    "Certificate $index: signature FAILED (${e.javaClass.simpleName})"
                }
            }
        }
        val time = chain.mapIndexed { index, cert ->
            try {
                cert.checkValidity()
                "Certificate $index: currently valid"
            } catch (e: Exception) {
                "Certificate $index: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        return LocalValidation(
            signatureLinks = links,
            timeValidity = time,
            chainOrder = if (chain.isEmpty()) "EMPTY" else "Returned order preserved; expected leaf first"
        )
    }
}
