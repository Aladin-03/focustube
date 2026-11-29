package dev.aladins.focustube.domain.model

import java.time.LocalDate

/** Items of one calendar day, newest first (History). */
data class DayGroup<T>(val date: LocalDate, val items: List<T>)
