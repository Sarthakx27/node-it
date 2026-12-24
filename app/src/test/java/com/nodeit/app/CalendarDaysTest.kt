package com.nodeit.app

import com.nodeit.app.history.calendarDays
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class CalendarDaysTest {
    @Test
    fun blanksPutTheFirstUnderItsWeekday() {
        // 1 December 2026 is a Tuesday.
        val december = YearMonth.of(2026, 12)
        assertEquals(1, calendarDays(december, DayOfWeek.MONDAY).indexOf(LocalDate.of(2026, 12, 1)))
        assertEquals(2, calendarDays(december, DayOfWeek.SUNDAY).indexOf(LocalDate.of(2026, 12, 1)))
        assertEquals(1 + 31, calendarDays(december, DayOfWeek.MONDAY).size)
    }

    @Test
    fun noBlanksWhenTheMonthStartsTheWeek() {
        val days = calendarDays(YearMonth.of(2026, 2), DayOfWeek.SUNDAY)
        assertEquals(LocalDate.of(2026, 2, 1), days.first())
        assertEquals(28, days.size)
    }
}
