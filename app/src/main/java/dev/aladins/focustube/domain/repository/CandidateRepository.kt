package dev.aladins.focustube.domain.repository

import dev.aladins.focustube.core.common.result.AppResult
import dev.aladins.focustube.domain.model.Candidate
import dev.aladins.focustube.domain.model.Region

/**
 * Gathers videos from YouTube for AI lists (For you; Roadmap and AI search later). Every call goes
 * through the quota counter.
 */
interface CandidateRepository {
    /**
     * One `search.list` per phrase (50 results, 100 units each), `regionCode` taking [regions] in
     * turn. Video ids in order, without duplicates. Stops at the first error.
     */
    suspend fun search(phrases: List<String>, regions: List<Region>): AppResult<List<String>>

    /**
     * Details of [ids] (`videos.list`) and of their channels (`channels.list`), 50 per call (1 unit
     * each). Both are saved, so a picked channel can be followed without another call. Ids YouTube
     * no longer has are left out.
     */
    suspend fun details(ids: List<String>): AppResult<List<Candidate>>
}
