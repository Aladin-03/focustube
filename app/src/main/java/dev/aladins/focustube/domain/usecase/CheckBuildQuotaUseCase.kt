package dev.aladins.focustube.domain.usecase

import dev.aladins.focustube.core.common.result.AppError
import dev.aladins.focustube.domain.repository.QuotaRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * Before a big build spends anything (For you Refresh, roadmap build): null when at least
 * [minUnits] of today's YouTube limit are left, otherwise [AppError.QuotaExceeded] (used up) or
 * [AppError.NotEnoughQuota].
 */
class CheckBuildQuotaUseCase @Inject constructor(private val quota: QuotaRepository) {
    suspend operator fun invoke(minUnits: Long): AppError? {
        val today = quota.observeToday().first()
        return when {
            today.isExhausted -> AppError.QuotaExceeded
            today.dailyLimit - today.usedToday < minUnits -> AppError.NotEnoughQuota
            else -> null
        }
    }
}
