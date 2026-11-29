package dev.keyinspector.attestation

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.UUID

data class AttestationCapture(
    val alias: String,
    val challenge: ByteArray,
    val chain: List<X509Certificate>,
    val deviceApi: Int = Build.VERSION.SDK_INT
)

class AttestationManager {
    fun capture(): AttestationCapture {
        val alias = "keyinspector-${UUID.randomUUID()}"
        val challenge = ByteArray(32).also(SecureRandom()::nextBytes)

        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
        )
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setAttestationChallenge(challenge)
            .build()

        val generator = KeyPairGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_EC,
            "AndroidKeyStore"
        )
        generator.initialize(spec)
        generator.generateKeyPair()

        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val chain = keyStore.getCertificateChain(alias)
            ?.mapNotNull { it as? X509Certificate }
            .orEmpty()

        // Keep the generated alias only long enough to retrieve the public certificate chain.
        // The private key is never exported.
        keyStore.deleteEntry(alias)

        check(chain.isNotEmpty()) {
            "Keystore did not return an X.509 attestation chain. This device/provider may not support attestation."
        }
        return AttestationCapture(alias, challenge, chain)
    }
}
