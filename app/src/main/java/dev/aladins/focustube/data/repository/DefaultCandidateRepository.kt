package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.local.dao.ChannelDao
import dev.aladins.focustube.data.local.dao.VideoDao
import dev.aladins.focustube.data.local.database.TransactionRunner
import dev.aladins.focustube.data.mapper.toDomain
import dev.aladins.focustube.data.mapper.toEntity
import dev.aladins.focustube.data.remote.youtube.YouTubeDataSource
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.model.Video
import dev.aladins.focustube.domain.repository.CandidateRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock

/** [CandidateRepository] on the YouTube data source (quota-counted); details are saved in Room. */
@Singleton
class DefaultCandidateRepository @Inject constructor(
    private val youTube: YouTubeDataSource,
    private val videoDao: VideoDao,
    private val channelDao: ChannelDao,
    private val transaction: TransactionRunner,
    private val clock: Clock
) : CandidateRepository {
    override suspend fun search(
        phrases: List<String>,
        regions: List<Region>,
        onSearched: (done: Int) -> Unit
    ): AppResult<List<String>> {
        if (regions.isEmpty()) return AppResult.Success(emptyList())
        val ids = mutableListOf<String>()
        phrases.forEachIndexed { i, phrase ->
            when (val page = youTube.search(phrase, regions[i % regions.size].code, pageToken = null)) {
                is AppResult.Success -> ids += page.value.items.mapNotNull { it.id.videoId }
                is AppResult.Failure -> return page
            }
            onSearched(i + 1)
        }
        return AppResult.Success(ids.distinct())
    }

    override suspend fun saved(videos: List<Video>): List<Candidate> {
        val channels = channelDao.getAll(videos.map { it.channelId }.distinct()).associateBy { it.youtubeId }
        return videos.map { Candidate(it, channels[it.channelId]?.subscriberCount, country = null) }
    }

    override suspend fun details(ids: List<String>): AppResult<List<Candidate>> {
        if (ids.isEmpty()) return AppResult.Success(emptyList())
        val videos = when (val result = youTube.videos(ids)) {
            is AppResult.Success -> result.value
            is AppResult.Failure -> return result
        }
        val channels = when (val result = youTube.channels(videos.map { it.snippet.channelId })) {
            is AppResult.Success -> result.value.associateBy { it.id }
            is AppResult.Failure -> return result
        }
        val now = clock.now()
        val videoEntities = videos.map { it.toEntity(now) }
        transaction {
            videoDao.upsertAll(videoEntities)
            channelDao.upsertDetails(channels.values.mapNotNull { it.toEntity(now) })
        }
        return AppResult.Success(
            videoEntities.map { entity ->
                val channel = channels[entity.channelId]
                Candidate(
                    video = entity.toDomain(),
                    subscriberCount = channel?.toEntity(now)?.subscriberCount,
                    country = channel?.snippet?.country?.takeIf { it.isNotBlank() }
                )
            }
        )
    }
}
