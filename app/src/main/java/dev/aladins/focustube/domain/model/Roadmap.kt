package dev.aladins.focustube.domain.model

import kotlin.time.Instant

/** The stages a roadmap can use, in learning order (REQUIREMENTS "Roadmap"). */
enum class StageName { Intro, Beginner, Intermediate, Advanced, Pro }

/** One video choice in a stage, with OpenAI's one-line [reason]. */
data class RoadmapVideo(
    val video: Video,
    val rank: Int,
    val reason: String,
    val isNewVoice: Boolean,
    /** As [Pick.contentChecked]. */
    val contentChecked: Boolean? = null,
    /** As [Pick.lang]. */
    val lang: String? = null
)

/** A stage of a roadmap: its [name], the "what you'll learn" line, Done, and 0 to 5 alternative videos. */
data class RoadmapStage(
    val position: Int,
    val name: StageName,
    val learnLine: String,
    val doneAt: Instant?,
    val videos: List<RoadmapVideo>
) {
    val isDone: Boolean get() = doneAt != null
}

/** A saved roadmap: one per persona and topic. [regions] are the ones it was built with. */
data class Roadmap(
    val id: Long,
    val personaId: Long,
    val topic: String,
    val regions: List<Region>,
    val createdAt: Instant,
    val builtAt: Instant,
    val stages: List<RoadmapStage>,
    /** v1.1: the content languages it was built with (changing them rebuilds it). */
    val languages: ContentLanguages = ContentLanguages.ENGLISH
)

/** A roadmap in the list (screen 20): "2 OF 5 STAGES DONE · SAVED 2 D AGO". */
data class RoadmapSummary(
    val id: Long,
    val topic: String,
    val stageCount: Int,
    val doneCount: Int,
    val builtAt: Instant
)

/** A stage as OpenAI planned it, with the search phrase that finds its videos. */
data class PlannedStage(val name: StageName, val learnLine: String, val searchPhrase: String)

/** A candidate OpenAI chose for a stage, with its reason. */
data class AssignedVideo(
    val candidate: Candidate,
    val reason: String,
    val contentChecked: Boolean? = null,
    val lang: String? = null
)
