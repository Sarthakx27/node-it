package com.nodeit.app.history

import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit
import kotlin.random.Random

private const val MAX_THROWBACKS = 5
private const val OLD_ENOUGH_DAYS = 14L

data class Throwback(val note: SavedNote, val label: String)

/** Notes from this day in earlier months and years, and one older note that changes every day. */
fun throwbacks(notes: List<SavedNote>, today: LocalDate): List<Throwback> {
    val onThisDay = notes.mapNotNull { note ->
        val age = Period.between(note.day, today)
        val label = when {
            age.days != 0 || age.isZero || age.isNegative -> return@mapNotNull null
            age.months == 0 -> count(age.years.toLong(), "year")
            else -> count(age.toTotalMonths(), "month")
        }
        Throwback(note, "$label ago today")
    }
    val picked = onThisDay.map { it.note.id }.toSet()
    val older = notes.filter { it.day <= today.minusDays(OLD_ENOUGH_DAYS) && it.id !in picked }
    val surprise = older.randomOrNull(Random(today.toEpochDay()))?.let {
        Throwback(it, "${count(ChronoUnit.DAYS.between(it.day, today), "day")} ago")
    }
    return onThisDay.take(MAX_THROWBACKS - 1) + listOfNotNull(surprise)
}

/** For example "1 year, 11 months and 4 days". */
fun timeTogether(since: LocalDate, today: LocalDate): String {
    val time = Period.between(since, today)
    val parts = buildList {
        if (time.years > 0) add(count(time.years.toLong(), "year"))
        if (time.months > 0) add(count(time.months.toLong(), "month"))
        if (time.days > 0 || isEmpty()) add(count(time.days.toLong(), "day"))
    }
    return if (parts.size == 1) parts[0] else parts.dropLast(1).joinToString() + " and " + parts.last()
}

private fun count(number: Long, unit: String) = if (number == 1L) "1 $unit" else "$number ${unit}s"
