package dev.aladins.focustube.domain.model

/** A chapter of a video, read from its description: it starts [startSeconds] in and is called [title]. */
data class Chapter(val startSeconds: Long, val title: String)

/**
 * The index of the chapter playing at [positionSeconds]: the last one that started at or before it
 * (-1 when there are none, or before the first).
 */
fun List<Chapter>.currentIndex(positionSeconds: Float): Int = indexOfLast { it.startSeconds <= positionSeconds }
