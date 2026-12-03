package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.data.local.entity.ChannelUploadEntity
import dev.aladins.focustube.data.local.entity.PersonaChannelEntity
import dev.aladins.focustube.testing.ChannelTestRig
import dev.aladins.focustube.testing.videoEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Own-channel matches for AI search: every word, newest first, at most 10, no live videos. */
class OwnChannelMatchesUseCaseTest {
    private val rig = ChannelTestRig()
    private val matches = OwnChannelMatchesUseCase(rig.repository)

    private suspend fun upload(
        id: String,
        title: String,
        description: String = "",
        channel: String = "UC_a",
        at: Long,
        length: Long = 600
    ) {
        rig.videoDao.upsertAll(
            listOf(
                videoEntity(
                    id,
                    channel,
                    publishedAt = at,
                    durationSec = length
                ).copy(title = title, description = description)
            )
        )
        rig.dao.insertUploads(listOf(ChannelUploadEntity(channel, id, at)))
    }

    @Test
    fun everyWordInTitleOrDescription_newestFirst_punctuationAndCaseIgnored() = runTest {
        rig.dao.follow(PersonaChannelEntity(1, "UC_a", 1))
        upload("both", "Travis-Picking lesson", at = 3)
        upload("split", "Travis", description = "A PICKING pattern!", at = 2)
        upload("one", "Travis only", at = 4)
        upload("live", "Travis picking LIVE", at = 5, length = 0)
        assertEquals(listOf("both", "split"), matches(1, "travis, picking?").map { it.video.id })
        assertEquals(true, matches(1, "Travis picking").all { it.isOwnChannel && it.country == null })
    }

    @Test
    fun onlyThisPersonasChannels_atMostTen() = runTest {
        rig.dao.follow(PersonaChannelEntity(1, "UC_a", 1))
        rig.dao.follow(PersonaChannelEntity(2, "UC_b", 1))
        (1..12).forEach { upload("a$it", "Blues lick $it", at = it.toLong()) }
        upload("b1", "Blues lick", channel = "UC_b", at = 99)
        val found = matches(1, "blues")
        assertEquals(10, found.size)
        assertEquals("a12", found.first().video.id)
        assertEquals(emptyList<String>(), matches(1, "  ").map { it.video.id })
    }
}
