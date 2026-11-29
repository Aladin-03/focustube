package dev.aladins.focustube.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Row in `feedback` (since v6): a persona's thumb on a video. One row per video: a new thumb
 * replaces the old one, undo deletes the row. [type] is UP or DOWN. [channelId] is kept so the row
 * still means something after the video's details are cleaned up.
 */
@Entity(
    tableName = "feedback",
    primaryKeys = ["persona_id", "video_id"],
    foreignKeys = [ForeignKey(entity = PersonaEntity::class, parentColumns = ["id"], childColumns = ["persona_id"])],
    indices = [Index("video_id")]
)
data class FeedbackEntity(
    @ColumnInfo(name = "persona_id") val personaId: Long,
    @ColumnInfo(name = "video_id") val videoId: String,
    @ColumnInfo(name = "channel_id") val channelId: String,
    val type: String,
    val at: Long
)

/** Row in `hidden_channel` (since v6): "Never show this channel" for a persona. */
@Entity(
    tableName = "hidden_channel",
    primaryKeys = ["persona_id", "channel_id"],
    foreignKeys = [ForeignKey(entity = PersonaEntity::class, parentColumns = ["id"], childColumns = ["persona_id"])],
    indices = [Index("channel_id")]
)
data class HiddenChannelEntity(
    @ColumnInfo(name = "persona_id") val personaId: Long,
    @ColumnInfo(name = "channel_id") val channelId: String,
    val at: Long
)

/** A hidden channel with the name and avatar saved for it (null if its details are gone). */
data class HiddenChannelRow(
    @ColumnInfo(name = "channel_id") val channelId: String,
    val at: Long,
    val title: String?,
    @ColumnInfo(name = "avatar_url") val avatarUrl: String?
)
