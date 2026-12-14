package dev.aladins.focustube.domain.model

/** A chapter of a video, read from its description: it starts [startSeconds] in and is called [title]. */
data class Chapter(val startSeconds: Long, val title: String)
