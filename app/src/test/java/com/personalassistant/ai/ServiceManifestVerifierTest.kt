package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceManifestVerifierTest {
    private val envelope = """{"payload":"eyJzY2hlbWFWZXJzaW9uIjoxLCJtYW5pZmVzdFZlcnNpb24iOiJvZmZsaW5lLWJvb3RzdHJhcC0xIiwiaXNzdWVkQXQiOjE3OTY3MTc3MjUzNjAsImV4cGlyZXNBdCI6MTc5NjczOTMyNTM2MCwic2VydmljZUVuYWJsZWQiOmZhbHNlLCJ0dXRvckJhc2VVcmwiOm51bGwsIm1pbmltdW1BcHBWZXJzaW9uQ29kZSI6MX0","signature":"iaQNvlKc_eFl2L8xPq4sjh5BkGdEiJAuHiYJFUolA06Q1orO_4gurerCrmIFwzj2JZQofKDcLYfxgt7vHtw_AA"}"""

    @Test
    fun verifiesPinnedSignatureAndReadsDisabledBootstrapManifest() {
        val manifest = ServiceManifestVerifier.verify(
            envelopeText = envelope,
            pinnedPublicJwk = ServiceManifestTrust.PINNED_PUBLIC_JWK,
            nowMillis = 1_796_717_725_360L,
            appVersionCode = 11
        )
        assertEquals("offline-bootstrap-1", manifest.manifestVersion)
        assertFalse(manifest.serviceEnabled)
        assertEquals(null, manifest.tutorBaseUrl)
        assertEquals(1L, manifest.minimumAppVersionCode)
    }

    @Test
    fun rejectsModifiedPayloadAndSignature() {
        val modifiedPayload = envelope.replaceFirst("eyJz", "fyJz")
        assertThrows(ServiceManifestException::class.java) {
            ServiceManifestVerifier.verify(
                modifiedPayload,
                ServiceManifestTrust.PINNED_PUBLIC_JWK,
                nowMillis = 1_796_717_725_360L,
                appVersionCode = 11
            )
        }
        val modifiedSignature = envelope.replaceFirst("iaQN", "jaQN")
        assertThrows(ServiceManifestException::class.java) {
            ServiceManifestVerifier.verify(
                modifiedSignature,
                ServiceManifestTrust.PINNED_PUBLIC_JWK,
                nowMillis = 1_796_717_725_360L,
                appVersionCode = 11
            )
        }
    }

    @Test
    fun rejectsExpiredManifest() {
        assertThrows(ServiceManifestException::class.java) {
            ServiceManifestVerifier.verify(
                envelope,
                ServiceManifestTrust.PINNED_PUBLIC_JWK,
                nowMillis = 1_796_739_325_361L,
                appVersionCode = 11
            )
        }
    }


    @Test
    fun rejectsAppsBelowManifestMinimumVersion() {
        assertThrows(ServiceManifestException::class.java) {
            ServiceManifestVerifier.verify(
                envelope,
                ServiceManifestTrust.PINNED_PUBLIC_JWK,
                nowMillis = 1_796_717_725_360L,
                appVersionCode = 0
            )
        }
    }

    @Test
    fun rejectsManifestIssuedTooFarInTheFuture() {
        assertThrows(ServiceManifestException::class.java) {
            ServiceManifestVerifier.verify(
                envelope,
                ServiceManifestTrust.PINNED_PUBLIC_JWK,
                nowMillis = 1_796_717_425_359L,
                appVersionCode = 11
            )
        }
    }


    @Test
    fun rejectsManifestRollbackAndSameTimestampPayloadReplacement() {
        val current = ServiceManifestVerifier.verify(
            envelope,
            ServiceManifestTrust.PINNED_PUBLIC_JWK,
            nowMillis = 1_796_717_725_360L,
            appVersionCode = 11
        )
        assertFalse(
            ServiceManifestReplayPolicy.isRollback(current.issuedAt, current.payloadDigest, current)
        )
        assertTrue(
            ServiceManifestReplayPolicy.isRollback(current.issuedAt + 1, current.payloadDigest, current)
        )
        assertTrue(
            ServiceManifestReplayPolicy.isRollback(
                current.issuedAt,
                current.payloadDigest,
                current.copy(payloadDigest = "different-signed-payload")
            )
        )
    }

    @Test
    fun p1363AndDerSignatureConversionsRoundTrip() {
        val raw = ByteArray(64).apply {
            this[0] = 0x80.toByte()
            this[31] = 0x01
            this[32] = 0x7f
            this[63] = 0x02
        }
        val der = ecdsaP1363ToDer(raw)
        assertTrue(der.size > raw.size)
        assertEquals(raw.toList(), ecdsaDerToP1363(der).toList())
    }
}
