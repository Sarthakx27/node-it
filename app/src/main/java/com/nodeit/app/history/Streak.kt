package com.nodeit.app.history

import java.time.LocalDate

/** Says that one of the two sent something on this day. */
data class Shared(val coupleId: String, val day: LocalDate, val fromPartner: Boolean)

data class Streak(val days: Int, val paused: Boolean, val mineToday: Boolean, val partnerToday: Boolean)

/** Counts the days on which both sent something. Missing a day only pauses the streak and never lowers it. */
fun streak(shared: Collection<Shared>, coupleId: String, today: LocalDate): Streak {
    val (partner, mine) = shared.filter { it.coupleId == coupleId }.partition { it.fromPartner }
    val partnerDays = partner.map { it.day }.toSet()
    val myDays = mine.map { it.day }.toSet()
    val both = myDays intersect partnerDays
    return Streak(
        days = both.size,
        paused = both.isNotEmpty() && both.max() < today.minusDays(1),
        mineToday = today in myDays,
        partnerToday = today in partnerDays,
    )
}
