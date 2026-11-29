package dev.keyinspector.certificate

import dev.keyinspector.model.CertificateInfo
import org.json.JSONArray
import org.json.JSONObject
import java.security.cert.X509Certificate
import java.util.Base64

object CertificateExporter {
    fun pem(cert: X509Certificate): ByteArray {
        val body = Base64.getMimeEncoder(64, byteArrayOf(10)).encodeToString(cert.encoded)
        return ("-----BEGIN CERTIFICATE-----\n$body\n-----END CERTIFICATE-----\n")
            .toByteArray(Charsets.US_ASCII)
    }

    fun der(cert: X509Certificate): ByteArray = cert.encoded

    fun json(infos: List<CertificateInfo>, deviceApi: Int, challengeHex: String): ByteArray {
        val root = JSONObject()
            .put("schemaVersion", 1)
            .put("generatedAtEpochMillis", System.currentTimeMillis())
            .put("deviceApi", deviceApi)
            .put("challengeHex", challengeHex)
            .put("note", "This report describes the returned attestation certificate chain, not a raw device Keybox file.")
        val array = JSONArray()
        infos.forEach { info ->
            array.put(JSONObject()
                .put("index", info.index)
                .put("role", info.role)
                .put("subject", info.subject)
                .put("issuer", info.issuer)
                .put("serialNumberHex", info.serialNumber)
                .put("notBefore", info.notBefore)
                .put("notAfter", info.notAfter)
                .put("validityAtInspectionTime", info.validity)
                .put("sha256", info.sha256)
                .put("signatureAlgorithm", info.signatureAlgorithm)
                .put("publicKeyAlgorithm", info.publicKeyAlgorithm)
                .put("publicKeyBits", info.publicKeyBits))
        }
        root.put("certificates", array)
        return root.toString(2).toByteArray(Charsets.UTF_8)
    }

    fun pemBundle(chain: List<X509Certificate>): ByteArray =
        chain.flatMap { pem(it).toList() }.toByteArray()
}
