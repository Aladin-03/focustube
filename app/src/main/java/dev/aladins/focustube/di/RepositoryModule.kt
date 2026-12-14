package dev.aladins.focustube.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.aladins.focustube.data.local.database.RoomTransactionRunner
import dev.aladins.focustube.data.local.database.TransactionRunner
import dev.aladins.focustube.data.remote.captions.CaptionBlockStore
import dev.aladins.focustube.data.remote.captions.PreferencesCaptionBlockStore
import dev.aladins.focustube.data.repository.DefaultCandidateRepository
import dev.aladins.focustube.data.repository.DefaultCaptionRepository
import dev.aladins.focustube.data.repository.DefaultChannelRepository
import dev.aladins.focustube.data.repository.DefaultContentScoreRepository
import dev.aladins.focustube.data.repository.DefaultFeedbackRepository
import dev.aladins.focustube.data.repository.DefaultHiddenChannelRepository
import dev.aladins.focustube.data.repository.DefaultHistoryRepository
import dev.aladins.focustube.data.repository.DefaultPersonaRepository
import dev.aladins.focustube.data.repository.DefaultPicksRepository
import dev.aladins.focustube.data.repository.DefaultQuotaRepository
import dev.aladins.focustube.data.repository.DefaultRelevanceRepository
import dev.aladins.focustube.data.repository.DefaultRoadmapRepository
import dev.aladins.focustube.data.repository.DefaultSearchRepository
import dev.aladins.focustube.data.repository.DefaultSettingsRepository
import dev.aladins.focustube.data.repository.DefaultSummaryRepository
import dev.aladins.focustube.data.repository.DefaultVideoRepository
import dev.aladins.focustube.data.repository.DefaultWatchLaterRepository
import dev.aladins.focustube.domain.repository.CandidateRepository
import dev.aladins.focustube.domain.repository.CaptionRepository
import dev.aladins.focustube.domain.repository.ChannelRepository
import dev.aladins.focustube.domain.repository.ContentScoreRepository
import dev.aladins.focustube.domain.repository.FeedbackRepository
import dev.aladins.focustube.domain.repository.HiddenChannelRepository
import dev.aladins.focustube.domain.repository.HistoryRepository
import dev.aladins.focustube.domain.repository.PersonaRepository
import dev.aladins.focustube.domain.repository.PicksRepository
import dev.aladins.focustube.domain.repository.QuotaRepository
import dev.aladins.focustube.domain.repository.RelevanceRepository
import dev.aladins.focustube.domain.repository.RoadmapRepository
import dev.aladins.focustube.domain.repository.SearchRepository
import dev.aladins.focustube.domain.repository.SettingsRepository
import dev.aladins.focustube.domain.repository.SummaryRepository
import dev.aladins.focustube.domain.repository.VideoRepository
import dev.aladins.focustube.domain.repository.WatchLaterRepository

/** Binds repository interfaces (domain) to their implementations (data). */
@Module
@InstallIn(SingletonComponent::class)
interface RepositoryModule {
    @Binds
    fun bindPersonaRepository(impl: DefaultPersonaRepository): PersonaRepository

    @Binds
    fun bindCaptionBlockStore(impl: PreferencesCaptionBlockStore): CaptionBlockStore

    @Binds
    fun bindTransactionRunner(impl: RoomTransactionRunner): TransactionRunner

    @Binds
    fun bindSearchRepository(impl: DefaultSearchRepository): SearchRepository

    @Binds
    fun bindVideoRepository(impl: DefaultVideoRepository): VideoRepository

    @Binds
    fun bindQuotaRepository(impl: DefaultQuotaRepository): QuotaRepository

    @Binds
    fun bindSettingsRepository(impl: DefaultSettingsRepository): SettingsRepository

    @Binds
    fun bindWatchLaterRepository(impl: DefaultWatchLaterRepository): WatchLaterRepository

    @Binds
    fun bindHistoryRepository(impl: DefaultHistoryRepository): HistoryRepository

    @Binds
    fun bindChannelRepository(impl: DefaultChannelRepository): ChannelRepository

    @Binds
    fun bindRelevanceRepository(impl: DefaultRelevanceRepository): RelevanceRepository

    @Binds
    fun bindPicksRepository(impl: DefaultPicksRepository): PicksRepository

    @Binds
    fun bindCandidateRepository(impl: DefaultCandidateRepository): CandidateRepository

    @Binds
    fun bindFeedbackRepository(impl: DefaultFeedbackRepository): FeedbackRepository

    @Binds
    fun bindHiddenChannelRepository(impl: DefaultHiddenChannelRepository): HiddenChannelRepository

    @Binds
    fun bindRoadmapRepository(impl: DefaultRoadmapRepository): RoadmapRepository

    @Binds
    fun bindCaptionRepository(impl: DefaultCaptionRepository): CaptionRepository

    @Binds
    fun bindContentScoreRepository(impl: DefaultContentScoreRepository): ContentScoreRepository

    @Binds
    fun bindSummaryRepository(impl: DefaultSummaryRepository): SummaryRepository
}
