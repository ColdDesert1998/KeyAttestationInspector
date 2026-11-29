package dev.keyinspector.certificate

import dev.keyinspector.model.CertificateInfo
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CertificateInspector {
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)

    fun parseAll(bytes: ByteArray): List<X509Certificate> {
        val factory = CertificateFactory.getInstance("X.509")
        return factory.generateCertificates(bytes.inputStream())
            .mapNotNull { it as? X509Certificate }
    }

    fun inspect(chain: List<X509Certificate>): List<CertificateInfo> {
        val now = Date()
        return chain.mapIndexed { index, cert ->
            val validity = try {
                cert.checkValidity(now)
                "VALID"
            } catch (_: java.security.cert.CertificateExpiredException) {
                "EXPIRED"
            } catch (_: java.security.cert.CertificateNotYetValidException) {
                "NOT_YET_VALID"
            }
            val keyBits = when (val key = cert.publicKey) {
                is java.security.interfaces.RSAKey -> key.modulus.bitLength()
                is java.security.interfaces.ECKey -> key.params.order.bitLength()
                else -> null
            }
            CertificateInfo(
                index = index,
                role = when (index) {
                    0 -> "Leaf"
                    chain.lastIndex -> if (index == 0) "Leaf" else "Last certificate in returned chain"
                    else -> "Intermediate $index"
                },
                subject = cert.subjectX500Principal.name,
                issuer = cert.issuerX500Principal.name,
                serialNumber = cert.serialNumber.toString(16).uppercase(Locale.US),
                notBefore = dateFormat.format(cert.notBefore),
                notAfter = dateFormat.format(cert.notAfter),
                sha256 = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
                    .joinToString("") { "%02X".format(it) },
                signatureAlgorithm = cert.sigAlgName,
                publicKeyAlgorithm = cert.publicKey.algorithm,
                publicKeyBits = keyBits,
                validity = validity,
                certificate = cert
            )
        }
    }
}
