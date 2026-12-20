package com.personalassistant.ai

/**
 * Pure state policy for a shallow tools/learning sub-page navigation stack.
 *
 * The Activity renders sub-pages by replacing a shared container's children. The
 * stack only records page keys; it holds no Android View references, so it can be
 * verified on the plain JVM. Rules required by the on-device feedback:
 *
 * - Re-entering the same sub-page must not leave a duplicate residual card: the
 *   existing occurrence is moved to the top instead of appended again.
 * - Every back action pops exactly one level; an empty stack returns null so the
 *   Activity can fall back to its default back behavior (finish).
 * - [reset] represents returning to the fixed home destination and discarding any
 *   category/feature entries that were pushed above it.
 */
internal class NavigationStackPolicy(private val maxDepth: Int = DEFAULT_MAX_DEPTH) {
    private val entries = mutableListOf<String>()

    val current: String? get() = entries.lastOrNull()
    val depth: Int get() = entries.size

    /** Add [key] on top; an existing occurrence of the same key is de-duplicated. */
    fun open(key: String) {
        require(key.isNotBlank()) { "navigation key must not be blank" }
        entries.remove(key)
        while (entries.size >= maxDepth) entries.removeAt(0)
        entries.add(key)
    }

    /** Discard prior entries and make [key] the single home-level destination. */
    fun reset(key: String) {
        entries.clear()
        open(key)
    }

    /**
     * Pop the current destination. Returns the previous destination, or null when
     * the stack was already empty (the caller should then use default back handling).
     */
    fun back(): String? {
        if (entries.isEmpty()) return null
        entries.removeAt(entries.lastIndex)
        return entries.lastOrNull()
    }

    fun clear() {
        entries.clear()
    }

    private companion object {
        const val DEFAULT_MAX_DEPTH = 8
    }
}
