package com.personalassistant.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Compact, versioned evidence ledger for the unified 1.1.2 test center.
 *
 * Only test metadata and outcomes are persisted. Prompts, transcripts, audio,
 * speaker embeddings and learning content must never be written here.
 */
internal object TestCenterResultLedger {
    const val SCHEMA_VERSION = 1
    const val PREFERENCES_KEY = "test_center_evidence_v1"
    const val DEFAULT_MAX_ENTRIES = 240

    fun encode(results: List<TestCaseResult>): String {
        val array = JSONArray()
        results.forEach { result -> array.put(result.toJson()) }
        return array.toString()
    }

    fun decode(encoded: String?): List<TestCaseResult> {
        if (encoded.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(encoded)
            buildList(array.length()) {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    runCatching { item.toResult() }.getOrNull()?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun append(
        existing: String?,
        additions: List<TestCaseResult>,
        maxEntries: Int = DEFAULT_MAX_ENTRIES
    ): String {
        val capacity = maxEntries.coerceAtLeast(1)
        val combined = decode(existing) + additions
        return encode(combined.takeLast(capacity))
    }

    private fun TestCaseResult.toJson() = JSONObject()
        .put("schema", SCHEMA_VERSION)
        .put("case_id", caseId)
        .put("revision", revision)
        .put("module", module.name)
        .put("outcome", outcome.name)
        .putNullable("started_at_ms", startedAtEpochMs)
        .putNullable("duration_ms", durationMs)
        .putNullable("reason", reason)
        .putNullable("error", error)
        .put("evidence", evidence.name)
        .putNullable("app_version", appVersion)
        .putNullable("source_sha", sourceSha)
        .putNullable("build_sha", buildSha)
        .putNullable("device_model", deviceModel)
        .putNullable("android_version", androidVersion)
        .putNullable("model_artifact", modelArtifact)
        .putNullable("backend", backend)

    private fun JSONObject.toResult(): TestCaseResult {
        require(optInt("schema", -1) == SCHEMA_VERSION) { "Unsupported evidence schema" }
        return TestCaseResult(
            caseId = getString("case_id"),
            revision = getInt("revision"),
            module = TestCenterModule.valueOf(getString("module")),
            outcome = TestCenterOutcome.valueOf(getString("outcome")),
            startedAtEpochMs = optLongOrNull("started_at_ms"),
            durationMs = optLongOrNull("duration_ms"),
            reason = optStringOrNull("reason"),
            error = optStringOrNull("error"),
            evidence = TestCenterEvidence.valueOf(getString("evidence")),
            appVersion = optStringOrNull("app_version"),
            sourceSha = optStringOrNull("source_sha"),
            buildSha = optStringOrNull("build_sha"),
            deviceModel = optStringOrNull("device_model"),
            androidVersion = optStringOrNull("android_version"),
            modelArtifact = optStringOrNull("model_artifact"),
            backend = optStringOrNull("backend")
        )
    }

    private fun JSONObject.putNullable(key: String, value: Any?): JSONObject =
        put(key, value ?: JSONObject.NULL)

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun JSONObject.optLongOrNull(key: String): Long? =
        if (!has(key) || isNull(key)) null else optLong(key)
}
