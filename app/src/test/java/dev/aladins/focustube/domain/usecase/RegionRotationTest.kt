package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.format.normalizeText
import dev.aladins.focustube.domain.model.Region
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The shared region order (For you and roadmaps), the Try-again cache and the one normalising rule. */
class RegionRotationTest {
    private fun r(vararg codes: String) = codes.map(::Region)

    @Test
    fun regionsTakeTurnsFromTheStart_newOnesFirst() {
        val six = r("US", "GB", "DE", "FR", "ES", "IT")
        assertEquals(r("US", "GB", "DE", "FR", "ES", "IT"), orderRegions(six, emptyList(), 0))
        assertEquals(r("ES", "IT", "US", "GB", "DE", "FR"), orderRegions(six, six, 4))
        assertEquals(r("IN", "DE", "FR", "ES", "IT", "US", "GB"), orderRegions(six + Region("IN"), six, 2))
        assertEquals(4, nextStart(0, 4, 6))
        assertEquals(2, nextStart(4, 4, 6))
        assertEquals(0, nextStart(3, 4, 0))
        assertEquals(emptyList<Region>(), orderRegions(emptyList(), six, 3))
    }

    @Test
    fun theCacheAnswersOnlyForTheSameKey() {
        val cache = CandidateCache<String, Int>()
        cache.put(1, "a", 7)
        assertEquals(7, cache.get(1, "a"))
        assertNull(cache.get(1, "b"))
        assertNull(cache.get(2, "a"))
        cache.clear(1)
        assertNull(cache.get(1, "a"))
    }

    @Test
    fun oneNormalisingRule() {
        assertEquals("learn linear regression", normalizeText("  Learn   LINEAR\nregression "))
    }
}
