package com.personalassistant.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudProviderFailoverPolicyTest {
    private fun failure(
        provider: CloudTutorProvider = CloudTutorProvider.GEMINI,
        status: Int? = 503,
        quota: Boolean = false,
        eligible: Boolean = false
    ) = CloudProviderFailure(provider, status, quota, "failure", eligible)

    @Test fun permitsExplicitQuotaAndTransientServiceFailures() {
        assertTrue(CloudProviderFailoverPolicy.mayFailoverToGroq(failure(status = 429, quota = true, eligible = true), false, false))
        assertTrue(CloudProviderFailoverPolicy.mayFailoverToGroq(failure(status = 503, eligible = true), false, false))
        assertTrue(CloudProviderFailoverPolicy.mayFailoverToGroq(failure(status = 408, eligible = true), false, false))
        assertTrue(CloudProviderFailoverPolicy.mayFailoverToGroq(failure(status = null, quota = true, eligible = true), false, false))
    }

    @Test fun rejectsAuthenticationConfigurationAndClientErrors() {
        listOf(400, 401, 403, 404, 422).forEach { status ->
            assertFalse(
                "HTTP $status must not trigger a second cloud request",
                CloudProviderFailoverPolicy.mayFailoverToGroq(failure(status = status), false, false)
            )
        }
        assertFalse(CloudProviderFailoverPolicy.mayFailoverToGroq(failure(status = null), false, false))
        assertFalse("HTTP status alone must not grant failover eligibility",
            CloudProviderFailoverPolicy.mayFailoverToGroq(failure(status = 503), false, false))
    }

    @Test fun rejectsPartialImageAndNonGeminiFailures() {
        assertFalse(CloudProviderFailoverPolicy.mayFailoverToGroq(failure(), true, false))
        assertFalse(CloudProviderFailoverPolicy.mayFailoverToGroq(failure(), false, true))
        assertFalse(
            CloudProviderFailoverPolicy.mayFailoverToGroq(
                failure(provider = CloudTutorProvider.GROQ), false, false
            )
        )
    }
}
