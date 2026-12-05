package dev.aladins.focustube.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.ApiKey
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.repository.VideoRepository
import dev.aladins.focustube.domain.usecase.CheckUploadsUseCase
import dev.aladins.focustube.domain.usecase.SyncChannelFeedUseCase
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Once a day: checks channels followed by active personas for new uploads (skipping any checked
 * in the last 20 hours), scores the new uploads for personas with a goal and an OpenAI key, and
 * refreshes kept video details older than 30 days. Needs a network
 * connection and a battery that isn't low. Skips quietly without a YouTube key. Stops quietly at the daily limit (tomorrow's run
 * continues) and retries later after a network error.
 */
@HiltWorker
class DailyUploadsWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val checkUploads: CheckUploadsUseCase,
    private val videos: VideoRepository,
    private val personas: PersonaRepository,
    private val syncFeed: SyncChannelFeedUseCase,
    private val settings: SettingsRepository
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // No YouTube key: nothing to check with. Skip quietly; tomorrow's run looks again.
        if (!settings.observeHasKey(ApiKey.YouTube).first()) return Result.success()
        val force = inputData.getBoolean(KEY_FORCE, false)
        return when (val result = checkUploads(personaId = null, force = force)) {
            is AppResult.Success -> {
                // Score the new uploads for goal personas with a key (and load any missing back
                // catalog). Failures here wait for the next run or the next time the feed opens.
                personas.observeActive().first().forEach { syncFeed(it.id) }
                videos.refreshStaleSavedVideos()
                Result.success()
            }

            is AppResult.Failure ->
                when (result.error) {
                    AppError.Network -> Result.retry()

                    // Daily limit, key problems, YouTube errors: try again on tomorrow's run.
                    else -> Result.success()
                }
        }
    }

    companion object {
        const val UNIQUE_NAME = "daily-uploads"

        /** Input flag (debug trigger only): check every channel, ignoring the 20-hour gap. */
        const val KEY_FORCE = "force"

        /** Network required, not on low battery. */
        val constraints: Constraints =
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

        /** Schedules the daily run once; calling it again keeps the existing schedule. */
        fun schedule(workManager: WorkManager) {
            val request =
                PeriodicWorkRequestBuilder<DailyUploadsWorker>(24, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                    .build()
            workManager.enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
