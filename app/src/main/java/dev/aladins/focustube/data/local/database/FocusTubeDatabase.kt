package dev.aladins.focustube.data.local.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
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
import dev.aladins.focustube.data.local.entity.ChannelEntity
import dev.aladins.focustube.data.local.entity.ChannelSearchEntity
import dev.aladins.focustube.data.local.entity.ChannelUploadEntity
import dev.aladins.focustube.data.local.entity.ContentScoreEntity
import dev.aladins.focustube.data.local.entity.FeedbackEntity
import dev.aladins.focustube.data.local.entity.HiddenChannelEntity
import dev.aladins.focustube.data.local.entity.HistoryEntity
import dev.aladins.focustube.data.local.entity.PersonaChannelEntity
import dev.aladins.focustube.data.local.entity.PersonaEntity
import dev.aladins.focustube.data.local.entity.PickBatchEntity
import dev.aladins.focustube.data.local.entity.PickEntity
import dev.aladins.focustube.data.local.entity.QuotaLogEntity
import dev.aladins.focustube.data.local.entity.RoadmapEntity
import dev.aladins.focustube.data.local.entity.RoadmapStageEntity
import dev.aladins.focustube.data.local.entity.RoadmapVideoEntity
import dev.aladins.focustube.data.local.entity.SearchCacheEntity
import dev.aladins.focustube.data.local.entity.SearchResultEntity
import dev.aladins.focustube.data.local.entity.VideoCaptionEntity
import dev.aladins.focustube.data.local.entity.VideoEntity
import dev.aladins.focustube.data.local.entity.VideoRelevanceEntity
import dev.aladins.focustube.data.local.entity.VideoSummaryEntity
import dev.aladins.focustube.data.local.entity.WatchLaterEntity

/**
 * The app's Room database.
 *
 * Schema changes: bump [version] and add an AutoMigration (or a written Migration for data
 * reshaping) from the previous version. Never use destructive fallback: an update must never
 * wipe personas, Watch later or History. Each version's schema JSON is committed in app/schemas.
 */
@Database(
    entities = [
        PersonaEntity::class,
        VideoEntity::class,
        SearchCacheEntity::class,
        SearchResultEntity::class,
        QuotaLogEntity::class,
        WatchLaterEntity::class,
        HistoryEntity::class,
        ChannelEntity::class,
        PersonaChannelEntity::class,
        ChannelUploadEntity::class,
        ChannelSearchEntity::class,
        VideoRelevanceEntity::class,
        PickBatchEntity::class,
        PickEntity::class,
        FeedbackEntity::class,
        HiddenChannelEntity::class,
        RoadmapEntity::class,
        RoadmapStageEntity::class,
        RoadmapVideoEntity::class,
        VideoCaptionEntity::class,
        ContentScoreEntity::class,
        VideoSummaryEntity::class
    ],
    version = 9,
    exportSchema = true,
    autoMigrations = [
        // v2 (Milestone 3): video, search_cache, search_result, quota_log.
        AutoMigration(from = 1, to = 2),
        // v3 (Milestone 4): watch_later, history.
        AutoMigration(from = 2, to = 3),
        // v4 (Milestone 5): channel, persona_channel, channel_upload, channel_search.
        AutoMigration(from = 3, to = 4),
        // v5 (Milestone 5.1): history.completed_at, channel.back_catalog_at, video_relevance.
        AutoMigration(from = 4, to = 5),
        // v6 (Milestone 6): pick_batch, pick, feedback, hidden_channel.
        AutoMigration(from = 5, to = 6),
        // v7 (Milestone 6.1): roadmap, roadmap_stage, roadmap_video.
        AutoMigration(from = 6, to = 7),
        // v8 (Milestone 7): search_cache.goal_hash, search_result.is_new_voice.
        AutoMigration(from = 7, to = 8),
        // v9 (Milestone 10, v1.1): video_caption, content_score, video_summary; video.audio_language;
        // languages on pick_batch, roadmap and search_cache (and in the search's unique index);
        // lang and content_checked (null = saved before v1.1) on pick, roadmap_video and search_result.
        AutoMigration(from = 8, to = 9)
    ]
)
abstract class FocusTubeDatabase : RoomDatabase() {
    abstract fun personaDao(): PersonaDao

    abstract fun videoDao(): VideoDao

    abstract fun searchDao(): SearchDao

    abstract fun quotaDao(): QuotaDao

    abstract fun watchLaterDao(): WatchLaterDao

    abstract fun historyDao(): HistoryDao

    abstract fun channelDao(): ChannelDao

    abstract fun relevanceDao(): RelevanceDao

    abstract fun picksDao(): PicksDao

    abstract fun feedbackDao(): FeedbackDao

    abstract fun hiddenChannelDao(): HiddenChannelDao

    abstract fun roadmapDao(): RoadmapDao

    abstract fun captionDao(): CaptionDao

    abstract fun contentScoreDao(): ContentScoreDao

    abstract fun summaryDao(): SummaryDao

    companion object {
        const val NAME = "focustube.db"
    }
}
