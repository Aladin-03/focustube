package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.local.dao.ContentScoreDao
import dev.aladins.focustube.domain.repository.ContentScoreRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** [ContentScoreRepository] on `content_score`. */
@Singleton
class DefaultContentScoreRepository @Inject constructor(private val dao: ContentScoreDao, private val clock: Clock) :
    ContentScoreRepository {
    override suspend fun removeStale() {
        dao.deleteOlderThan((clock.now() - MAX_AGE).toEpochMilliseconds())
    }

    private companion object {
        val MAX_AGE = 30.days
    }
}
