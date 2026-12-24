package com.nodeit.app.history

import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** LOCAL notes are never sent. For notes from the partner, only OPENED matters. */
enum class Delivery { LOCAL, WAITING, SENT, ON_WIDGET, OPENED }

/** Anything that has a place on the thread between two people. */
sealed interface FeedItem {
    val id: String
    val createdAt: Instant
    val fromPartner: Boolean
    /** Null for a note that was only saved on this phone. */
    val coupleId: String?
    val day: LocalDate get() = createdAt.atZone(ZoneId.systemDefault()).toLocalDate()
}

data class SavedText(
    override val id: String,
    override val createdAt: Instant,
    override val fromPartner: Boolean,
    val body: String,
    val sent: Boolean,
    override val coupleId: String? = null,
) : FeedItem

data class SavedNote(
    override val id: String,
    override val createdAt: Instant,
    val favourite: Boolean,
    override val fromPartner: Boolean,
    val delivery: Delivery,
    val picture: File,
    val thumbnail: File,
    /** How the note was drawn, if the sender included that. */
    val replay: File? = null,
    val video: File? = null,
    /** What was drawn on the video, on a see-through background. */
    val overlay: File? = null,
    override val coupleId: String? = null,
) : FeedItem {
    val isNew get() = fromPartner && delivery != Delivery.OPENED
}

/** Days of the month in calendar order, starting with a null for each blank cell before the 1st. */
fun calendarDays(month: YearMonth, firstDayOfWeek: DayOfWeek): List<LocalDate?> {
    val blanks = (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    return List(blanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
}
