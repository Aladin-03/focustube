package dev.aladins.focustube.data.remote.captions.dto

import kotlinx.serialization.Serializable

/** The parts of the Innertube player answer the caption reader needs. */
@Serializable
data class PlayerResponseDto(val playabilityStatus: PlayabilityStatusDto? = null, val captions: CaptionsDto? = null)

@Serializable
data class PlayabilityStatusDto(val status: String? = null, val reason: String? = null)

@Serializable
data class CaptionsDto(val playerCaptionsTracklistRenderer: TracklistDto? = null)

@Serializable
data class TracklistDto(val captionTracks: List<CaptionTrackDto>? = null)

/** One track: [kind] is "asr" for an auto-generated one. */
@Serializable
data class CaptionTrackDto(val baseUrl: String? = null, val languageCode: String? = null, val kind: String? = null)
