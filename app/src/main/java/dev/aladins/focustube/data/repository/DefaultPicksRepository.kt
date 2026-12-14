package dev.aladins.focustube.data.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.data.local.dao.PicksDao
import dev.aladins.focustube.data.local.database.TransactionRunner
import dev.aladins.focustube.data.local.entity.PickBatchEntity
import dev.aladins.focustube.data.local.entity.PickEntity
import dev.aladins.focustube.data.mapper.toDomain
import dev.aladins.focustube.data.mapper.toLevel
import dev.aladins.focustube.data.mapper.toRegions
import dev.aladins.focustube.data.mapper.toStored
import dev.aladins.focustube.data.mapper.toStoredRegions
import dev.aladins.focustube.data.remote.openai.OpenAiDataSource
import dev.aladins.focustube.data.remote.openai.prompts.PhrasesAnswer
import dev.aladins.focustube.data.remote.openai.prompts.PickPhrasesPrompt
import dev.aladins.focustube.data.remote.openai.prompts.PromptText
import dev.aladins.focustube.data.remote.openai.prompts.RankAnswer
import dev.aladins.focustube.data.remote.openai.prompts.RankPicksPrompt
import dev.aladins.focustube.data.remote.openai.prompts.toRanked
import dev.aladins.focustube.data.settings.AppPreferences
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.ContentLanguages
import dev.aladins.focustube.domain.model.FeedbackSummary
import dev.aladins.focustube.domain.model.LanguageGroup
import dev.aladins.focustube.domain.model.PICKS_PER_PAGE
import dev.aladins.focustube.domain.model.Pick
import dev.aladins.focustube.domain.model.PickBatch
import dev.aladins.focustube.domain.model.RankedPick
import dev.aladins.focustube.domain.model.Region
import dev.aladins.focustube.domain.repository.PicksRepository
import dev.aladins.focustube.domain.usecase.nextStart
import dev.aladins.focustube.domain.usecase.orderRegions
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** [PicksRepository] on Room, DataStore (pages shown) and OpenAI. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class DefaultPicksRepository @Inject constructor(
    private val dao: PicksDao,
    private val preferences: AppPreferences,
    private val openAi: OpenAiDataSource,
    private val json: Json,
    private val transaction: TransactionRunner,
    private val clock: Clock
) : PicksRepository {
    override fun observeLatest(personaId: Long, languages: ContentLanguages): Flow<PickBatch?> =
        dao.observeLatest(personaId, languages.stored).flatMapLatest { batch ->
            if (batch == null) {
                flowOf(null)
            } else {
                dao.observePicks(batch.id).map { rows ->
                    batch.toDomain(rows.map { it.toDomain() }, decodePhrases(batch.phrases))
                }
            }
        }

    override suspend fun batch(batchId: Long): PickBatch? {
        val batch = dao.batch(batchId) ?: return null
        return batch.toDomain(dao.observePicks(batchId).first().map { it.toDomain() }, decodePhrases(batch.phrases))
    }

    override fun observePagesShown(personaId: Long, batchId: Long): Flow<Int> =
        preferences.picksPagesShown(personaId, batchId)

    override suspend fun setPagesShown(personaId: Long, batchId: Long, pages: Int) =
        preferences.setPicksPagesShown(personaId, batchId, pages)

    override fun goalHash(goal: String): String = GoalHash.forGoal(goal)

    override fun observeView(personaId: Long): Flow<String?> = preferences.picksView(personaId)

    override suspend fun setView(personaId: Long, view: String) = preferences.setPicksView(personaId, view)

    override suspend fun searchOrder(personaId: Long, regions: List<Region>): List<Region> {
        if (regions.isEmpty()) return regions
        val before = dao.latest(personaId)?.regions?.toRegions().orEmpty()
        // Reading doesn't move the turn: save does, once the batch is saved.
        return orderRegions(regions, before, preferences.picksRegionStart(personaId))
    }

    override suspend fun latestPhrases(personaId: Long): List<String> =
        dao.latest(personaId)?.let { decodePhrases(it.phrases) }.orEmpty()

    override suspend fun recentPickIds(personaId: Long, batches: Int): Set<String> =
        dao.recentVideoIds(personaId, batches).toSet()

    override suspend fun writePhrases(
        goal: String,
        feedback: FeedbackSummary,
        previous: List<String>,
        groups: List<LanguageGroup>,
        languages: ContentLanguages
    ): AppResult<List<Pair<String, LanguageGroup>>> {
        val told = if (languages.isEnglishOnly) emptyList() else groups
        val answer = openAi.chatJson(
            system = PickPhrasesPrompt.SYSTEM,
            user = PickPhrasesPrompt.user(goal, feedback, previous, groups.size, told),
            deserializer = PhrasesAnswer.serializer(),
            isUsable = { usablePhrases(it, groups).isNotEmpty() }
        )
        return when (answer) {
            is AppResult.Failure -> answer
            is AppResult.Success -> AppResult.Success(usablePhrases(answer.value, groups))
        }
    }

    override suspend fun rank(
        goal: String,
        feedback: FeedbackSummary,
        candidates: List<Candidate>,
        limit: Int,
        topUpBelow: Int
    ): AppResult<List<RankedPick>> {
        val first =
            when (val answer = ask(goal, feedback, candidates, limit, minOf(PICKS_PER_PAGE, candidates.size))) {
                is AppResult.Failure -> return answer
                is AppResult.Success -> answer.value
            }
        val chosen = first.map { it.candidate.video.id }.toSet()
        val rest = candidates.filter { it.video.id !in chosen }
        if (first.size >= topUpBelow || rest.isEmpty()) return AppResult.Success(first)
        // Too few: once more about the candidates it left out (0 YouTube units), added after the first ones.
        val more = ask(goal, feedback, rest, limit - first.size, enough = 1)
        return AppResult.Success(first + ((more as? AppResult.Success)?.value).orEmpty())
    }

    /** One rank call (with chatJson's retry); an answer with fewer than [enough] usable picks is asked again. */
    private suspend fun ask(
        goal: String,
        feedback: FeedbackSummary,
        candidates: List<Candidate>,
        limit: Int,
        enough: Int
    ): AppResult<List<RankedPick>> {
        val answer = openAi.chatJson(
            system = RankPicksPrompt.system(limit),
            user = RankPicksPrompt.user(goal, feedback, candidates),
            deserializer = RankAnswer.serializer(),
            isUsable = { it.toRanked(candidates, limit).size >= enough }
        )
        return when (answer) {
            is AppResult.Failure -> answer
            is AppResult.Success -> AppResult.Success(answer.value.toRanked(candidates, limit))
        }
    }

    override suspend fun save(batch: PickBatch, keep: Int, searches: Int): Long {
        val id = insertBatch(batch, keep)
        // The region turn moves on only now that the batch is saved (a failed Refresh leaves it).
        if (batch.regions.isNotEmpty()) {
            val start = preferences.picksRegionStart(batch.personaId)
            preferences.setPicksRegionStart(batch.personaId, nextStart(start, searches, batch.regions.size))
        }
        return id
    }

    private suspend fun insertBatch(batch: PickBatch, keep: Int): Long = transaction {
        val id = dao.insertBatch(
            PickBatchEntity(
                personaId = batch.personaId,
                createdAt = batch.createdAt.toEpochMilliseconds(),
                regions = batch.regions.toStoredRegions(),
                goalHash = batch.goalHash,
                phrases = json.encodeToString(PHRASES, batch.phrases),
                languages = batch.languages.stored
            )
        )
        dao.insertPicks(batch.picks.map { it.toEntity(id) })
        dao.keepNewest(batch.personaId, keep)
        id
    }

    override suspend fun replacePages(batchId: Long, fromPage: Int, picks: List<Pick>) = transaction {
        dao.deletePicksFrom(batchId, fromPage)
        dao.insertPicks(picks.map { it.toEntity(batchId) })
    }

    private fun Pick.toEntity(batchId: Long) = PickEntity(
        batchId,
        video.id,
        rank,
        page,
        reason,
        level?.toStored(),
        isNewVoice,
        lang = lang,
        contentChecked = contentChecked
    )

    override suspend fun removeStale() {
        dao.deleteOlderThan((clock.now() - MAX_AGE).toEpochMilliseconds())
    }

    /**
     * Non-blank, cleaned phrases without repeats (ignoring case), at most one per item of [groups].
     * With one group (English only) any usable phrases count; with several, each phrase takes the
     * group asked for in its place.
     */
    private fun usablePhrases(answer: PhrasesAnswer, groups: List<LanguageGroup>): List<Pair<String, LanguageGroup>> {
        val cleaned = answer.phrases.map { PromptText.clean(it) }
        val paired =
            if (groups.distinct().size == 1) {
                cleaned.map { it to groups.first() }
            } else {
                cleaned.take(groups.size).mapIndexed { i, phrase -> phrase to groups[i] }
            }
        return paired.filter { it.first.isNotBlank() }.distinctBy { it.first.lowercase() }.take(groups.size)
    }

    /** OpenAI's items in its order, each number used once and inside the list, with a reason; at most [limit]. */
    private fun decodePhrases(stored: String): List<String> = try {
        json.decodeFromString(PHRASES, stored)
    } catch (_: SerializationException) {
        emptyList()
    } catch (_: IllegalArgumentException) {
        emptyList()
    }

    private companion object {
        val PHRASES = ListSerializer(String.serializer())

        /** Batches older than this are deleted on app start; the screen then offers "Find picks". */
        val MAX_AGE = 30.days
    }
}
