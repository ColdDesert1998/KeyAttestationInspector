package dev.keyinspector.model

import java.security.cert.X509Certificate

data class CertificateInfo(
    val index: Int,
    val role: String,
    val subject: String,
    val issuer: String,
    val serialNumber: String,
    val notBefore: String,
    val notAfter: String,
    val sha256: String,
    val signatureAlgorithm: String,
    val publicKeyAlgorithm: String,
    val publicKeyBits: Int?,
    val validity: String,
    val certificate: X509Certificate
)
