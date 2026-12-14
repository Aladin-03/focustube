package dev.aladins.focustube.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The language choice: stored codes (the cache keys), the group order, and tags only with 2+ groups. */
class ContentLanguagesTest {
    private val both = ContentLanguages.of(listOf(LanguageGroup.HI_UR, LanguageGroup.ENGLISH))

    @Test
    fun storedAsSortedCodes_andReadBack() {
        assertEquals("en", ContentLanguages.ENGLISH.stored)
        assertEquals("en,hi,ur", both.stored)
        assertEquals(both, ContentLanguages.fromStored("en,hi,ur"))
        assertEquals(ContentLanguages.of(listOf(LanguageGroup.HI_UR)), ContentLanguages.fromStored("ur"))
        assertEquals(ContentLanguages.ENGLISH, ContentLanguages.fromStored(null))
        assertEquals(ContentLanguages.ENGLISH, ContentLanguages.fromStored(""))
        // Each choice is its own cache key.
        assertTrue(both.stored != ContentLanguages.ENGLISH.stored)
    }

    @Test
    fun groupsAreInAFixedOrder_englishThenHindiUrduThenByCode() {
        val three = ContentLanguages.of(listOf(LanguageGroup("es"), LanguageGroup.HI_UR, LanguageGroup.ENGLISH))
        assertEquals(listOf("en", "hi_ur", "es"), three.groups.map { it.key })
    }

    @Test
    fun tagsShowOnlyWithTwoOrMoreGroups() {
        assertFalse(ContentLanguages.ENGLISH.showsTags)
        assertNull(ContentLanguages.ENGLISH.tagLabel("en"))
        assertNull(ContentLanguages.of(listOf(LanguageGroup.HI_UR)).tagLabel("hi"))
        assertTrue(both.showsTags)
        assertEquals("HI+EN", both.tagLabel("hi,en"))
        assertEquals("EN", both.tagLabel("en"))
        assertNull(both.tagLabel(null))
    }

    @Test
    fun keeps_englishOnlyAlways_otherwiseNoSignalOrAChosenLanguage() {
        assertTrue(ContentLanguages.ENGLISH.keeps(listOf("es")))
        val hindi = ContentLanguages.of(listOf(LanguageGroup.HI_UR))
        assertTrue(hindi.keeps(emptyList()))
        assertTrue(hindi.keeps(listOf("ur")))
        assertFalse(hindi.keeps(listOf("en")))
        assertTrue(both.keeps(listOf("en")))
    }
}
