package dev.aladins.focustube.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import dev.aladins.focustube.data.local.dao.CaptionDao
import dev.aladins.focustube.data.local.dao.ChannelDao
import dev.aladins.focustube.data.local.dao.ContentScoreDao
import dev.aladins.focustube.data.local.dao.FeedbackDao
import dev.aladins.focustube.data.local.dao.HiddenChannelDao
import dev.aladins.focustube.data.local.dao.HistoryDao
import dev.aladins.focustube.data.local.dao.PersonaDao
import dev.aladins.focustube.data.local.dao.PicksDao
import dev.aladins.focustube.data.local.dao.QuotaDao
import dev.aladins.focustube.data.local.dao.RelevanceDao
import dev.aladins.focustube.data.local.dao.RoadmapDao
import dev.aladins.focustube.data.local.dao.SearchDao
import dev.aladins.focustube.data.local.dao.SummaryDao
import dev.aladins.focustube.data.local.dao.VideoDao
import dev.aladins.focustube.data.local.dao.WatchLaterDao
import dev.aladins.focustube.data.local.database.FocusTubeDatabase
import javax.inject.Singleton

/** Replaces the real database with a fresh in-memory one for every Hilt test. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [DatabaseModule::class])
object TestDatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FocusTubeDatabase =
        Room.inMemoryDatabaseBuilder(context, FocusTubeDatabase::class.java).build()

    @Provides
    fun providePersonaDao(database: FocusTubeDatabase): PersonaDao = database.personaDao()

    @Provides
    fun provideVideoDao(database: FocusTubeDatabase): VideoDao = database.videoDao()

    @Provides
    fun provideSearchDao(database: FocusTubeDatabase): SearchDao = database.searchDao()

    @Provides
    fun provideQuotaDao(database: FocusTubeDatabase): QuotaDao = database.quotaDao()

    @Provides
    fun provideWatchLaterDao(database: FocusTubeDatabase): WatchLaterDao = database.watchLaterDao()

    @Provides
    fun provideHistoryDao(database: FocusTubeDatabase): HistoryDao = database.historyDao()

    @Provides
    fun provideChannelDao(database: FocusTubeDatabase): ChannelDao = database.channelDao()

    @Provides
    fun provideRelevanceDao(database: FocusTubeDatabase): RelevanceDao = database.relevanceDao()

    @Provides
    fun providePicksDao(database: FocusTubeDatabase): PicksDao = database.picksDao()

    @Provides
    fun provideFeedbackDao(database: FocusTubeDatabase): FeedbackDao = database.feedbackDao()

    @Provides
    fun provideHiddenChannelDao(database: FocusTubeDatabase): HiddenChannelDao = database.hiddenChannelDao()

    @Provides
    fun provideRoadmapDao(database: FocusTubeDatabase): RoadmapDao = database.roadmapDao()

    @Provides
    fun provideCaptionDao(database: FocusTubeDatabase): CaptionDao = database.captionDao()

    @Provides
    fun provideContentScoreDao(database: FocusTubeDatabase): ContentScoreDao = database.contentScoreDao()

    @Provides
    fun provideSummaryDao(database: FocusTubeDatabase): SummaryDao = database.summaryDao()
}
