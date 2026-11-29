package dev.keyinspector.verify

import com.android.keyattestation.verifier.GoogleTrustAnchors
import com.android.keyattestation.verifier.Verifier
import com.android.keyattestation.verifier.getGoogleRevocationStatusFromWeb
import com.android.keyattestation.verifier.challengecheckers.ChallengeMatcher
import com.google.protobuf.ByteString
import java.security.cert.X509Certificate
import java.time.Instant

/**
 * Thin adapter around the upstream android/keyattestation verifier.
 *
 * Verification is run on-device only as a diagnostic. For a security decision,
 * send the chain and a server-issued challenge to a separately trusted backend.
 */
object LibraryVerifier {
    suspend fun verify(
        chain: List<X509Certificate>,
        challenge: ByteArray
    ): String {
        return try {
            val verifier = Verifier(
                GoogleTrustAnchors,
                ::getGoogleRevocationStatusFromWeb,
                { Instant.now() }
            )
            val result = verifier.verify(
                chain,
                ChallengeMatcher(ByteString.copyFrom(challenge))
            )
            result.toString()
        } catch (e: Exception) {
            "Verifier error: ${e.message ?: e.javaClass.simpleName}"
        }
    }
}
