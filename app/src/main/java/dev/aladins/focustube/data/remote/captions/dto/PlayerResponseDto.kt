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
data class TracklistDto(val captionTracks: List<CaptionTrackDto>? = null, val audioTracks: List<AudioTrackDto>? = null)

/**
 * One of the video's audio tracks (the original, or a dub). [captionTrackIndices] lists the caption
 * tracks in YouTube's order for it; the first auto track there transcribes the original speech.
 */
@Serializable
data class AudioTrackDto(val audioTrackId: String? = null, val captionTrackIndices: List<Int>? = null)

/** One track: [kind] is "asr" for an auto-generated one. */
@Serializable
data class CaptionTrackDto(val baseUrl: String? = null, val languageCode: String? = null, val kind: String? = null)
