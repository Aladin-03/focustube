package dev.aladins.focustube.data.settings

/**
 * The developer's YouTube key from `local.properties`, bound only in debug builds
 * (`src/debug/.../DevYouTubeKeyModule`). Release and staging have no binding and no key at all.
 * Used only when no key is saved and the developer hasn't switched it off.
 */
fun interface DevYouTubeKey {
    /** The key, or blank if `local.properties` has none. */
    fun value(): String
}
