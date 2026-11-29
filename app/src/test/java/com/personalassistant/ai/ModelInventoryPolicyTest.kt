package com.personalassistant.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelInventoryPolicyTest {
    @Test
    fun verificationStateTakesPrecedenceOverActiveTransfer() {
        assertEquals(
            ModelInventoryState.VERIFYING,
            ModelInventoryPolicy.state(
                fileExists = true,
                bytes = 100L,
                transferActive = true,
                verificationActive = true,
                verified = false
            )
        )
    }

    @Test
    fun missingAssetTakesPrecedenceOverVerificationMarker() {
        assertEquals(
            ModelInventoryState.NOT_INSTALLED,
            ModelInventoryPolicy.state(
                fileExists = false,
                bytes = 0L,
                transferActive = false,
                verificationActive = false,
                verified = true
            )
        )
    }

    @Test
    fun retainedAsrArchiveIsShownAsResumableBeforeVerification() {
        assertEquals(
            ModelInventoryState.RESUMABLE_DOWNLOAD,
            ModelInventoryPolicy.state(
                fileExists = true,
                bytes = 1024L,
                transferActive = false,
                verificationActive = false,
                verified = false,
                resumableDownload = true
            )
        )
    }

    @Test
    fun verifiedInstalledModelTakesPrecedenceOverRetainedArchive() {
        assertEquals(
            ModelInventoryState.VERIFIED,
            ModelInventoryPolicy.state(
                fileExists = true,
                bytes = 1024L,
                transferActive = false,
                verificationActive = false,
                verified = true,
                resumableDownload = true
            )
        )
    }

    @Test
    fun presentButUnverifiedAssetIsClearlyMarkedForVerification() {
        assertEquals(
            ModelInventoryState.PENDING_VERIFICATION,
            ModelInventoryPolicy.state(
                fileExists = true,
                bytes = 100L,
                transferActive = false,
                verificationActive = false,
                verified = false
            )
        )
    }
}
