package dev.aladins.focustube.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import dev.aladins.focustube.data.local.entity.HiddenChannelEntity
import dev.aladins.focustube.data.local.entity.HiddenChannelRow
import kotlinx.coroutines.flow.Flow

/** "Never show this channel", per persona. */
@Dao
interface HiddenChannelDao {
    /** The persona's hidden channels with their saved names, most recently hidden first. */
    @Query(
        "SELECT h.channel_id, h.at, c.title, c.avatar_url FROM hidden_channel h " +
            "LEFT JOIN channel c ON c.youtube_id = h.channel_id WHERE h.persona_id = :personaId ORDER BY h.at DESC"
    )
    fun observe(personaId: Long): Flow<List<HiddenChannelRow>>

    @Query("SELECT channel_id FROM hidden_channel WHERE persona_id = :personaId")
    fun observeIds(personaId: Long): Flow<List<String>>

    @Upsert
    suspend fun upsert(hidden: HiddenChannelEntity)

    @Query("DELETE FROM hidden_channel WHERE persona_id = :personaId AND channel_id = :channelId")
    suspend fun delete(personaId: Long, channelId: String)

    /** Persona delete: removes all of the persona's `hidden_channel` rows. */
    @Query("DELETE FROM hidden_channel WHERE persona_id = :personaId")
    suspend fun deleteForPersona(personaId: Long)
}
