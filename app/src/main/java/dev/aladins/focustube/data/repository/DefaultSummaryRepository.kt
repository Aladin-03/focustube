package dev.aladins.focustube.data.repository

import dev.aladins.focustube.data.local.dao.SummaryDao
import dev.aladins.focustube.domain.repository.SummaryRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** [SummaryRepository] on `video_summary`. */
@Singleton
class DefaultSummaryRepository @Inject constructor(private val dao: SummaryDao, private val clock: Clock) :
    SummaryRepository {
    override suspend fun removeStale() {
        dao.deleteOlderThan((clock.now() - MAX_AGE).toEpochMilliseconds())
    }

    private companion object {
        val MAX_AGE = 30.days
    }
}
