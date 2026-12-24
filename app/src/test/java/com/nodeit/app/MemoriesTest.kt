package com.nodeit.app

import com.nodeit.app.history.Delivery
import com.nodeit.app.history.SavedNote
import com.nodeit.app.history.throwbacks
import com.nodeit.app.history.timeTogether
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

class MemoriesTest {
    private val today = LocalDate.of(2026, 12, 24)

    @Test
    fun timeTogetherReadsNaturally() {
        assertEquals("1 year, 11 months and 4 days", timeTogether(LocalDate.of(2025, 1, 20), today))
        assertEquals("1 month", timeTogether(LocalDate.of(2026, 11, 24), today))
        assertEquals("2 years and 1 day", timeTogether(LocalDate.of(2024, 12, 23), today))
        assertEquals("0 days", timeTogether(today, today))
    }

    @Test
    fun sameDayInEarlierMonthsAndYearsComesBack() {
        val notes = listOf("2026-12-24", "2026-12-20", "2026-11-24", "2025-12-24", "2025-10-24").map(::note)
        val found = throwbacks(notes, today).associate { it.note.id to it.label }
        assertEquals(mapOf("2026-11-24" to "1 month ago today", "2025-12-24" to "1 year ago today", "2025-10-24" to "14 months ago today"), found)
    }

    @Test
    fun oneOlderNoteIsPickedForTheWholeDay() {
        val notes = (1..9).map { note("2026-10-0$it") }
        val picked = throwbacks(notes, today).single()
        assertEquals(picked, throwbacks(notes, today).single())
        assertTrue(picked.label.endsWith("days ago"))
        assertTrue((0L..20L).map { throwbacks(notes, today.plusDays(it)).last().note.id }.toSet().size > 1)
    }

    @Test
    fun recentNotesAreNotThrowbacks() = assertTrue(throwbacks(listOf(note("2026-12-20")), today).isEmpty())

    private fun note(day: String) = SavedNote(
        day, LocalDate.parse(day).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant(),
        favourite = false, fromPartner = true, Delivery.OPENED, File("picture"), File("thumbnail"),
    )
}
