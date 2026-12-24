package com.nodeit.app.history

import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** LOCAL notes are never sent. For notes from the partner, only OPENED matters. */
enum class Delivery { LOCAL, WAITING, SENT, ON_WIDGET, OPENED }

data class SavedNote(
    val id: String,
    val createdAt: Instant,
    val favourite: Boolean,
    val fromPartner: Boolean,
    val delivery: Delivery,
    val picture: File,
    val thumbnail: File,
    /** How the note was drawn, if the sender included that. */
    val replay: File? = null,
) {
    val isNew get() = fromPartner && delivery != Delivery.OPENED
    val day: LocalDate get() = createdAt.atZone(ZoneId.systemDefault()).toLocalDate()
}

/** Days of the month in calendar order, starting with a null for each blank cell before the 1st. */
fun calendarDays(month: YearMonth, firstDayOfWeek: DayOfWeek): List<LocalDate?> {
    val blanks = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    return List(blanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
}
