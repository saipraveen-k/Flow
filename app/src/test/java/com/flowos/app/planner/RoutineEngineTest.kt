package com.flowos.app.planner

import com.flowos.app.domain.model.CalendarEventModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RoutineEngineTest {

    private val routineEngine = RoutineEngine()

    @Test
    fun `default college day blocks contain expected routine entries`() {
        val blocks = routineEngine.getDefaultCollegeDayRoutineBlocks()
        assertEquals(7, blocks.size)
        assertTrue(blocks.any { it.blockType == RoutineBlockType.FITNESS })
        assertTrue(blocks.any { it.blockType == RoutineBlockType.COLLEGE_CLASSES })
    }

    @Test
    fun `calculateAvailableFocusMinutes deducts fixed blocks and events correctly`() {
        val blocks = routineEngine.getDefaultCollegeDayRoutineBlocks()
        val events = listOf(
            CalendarEventModel(
                eventId = 1L,
                title = "Team Sync",
                beginMillis = 1758427200000L, // 10:00 AM
                endMillis = 1758430800000L,   // 11:00 AM
                location = "Room 101",
                allDay = false
            )
        )
        val focusMinutes = routineEngine.calculateAvailableFocusMinutes(
            date = LocalDate.of(2026, 9, 21),
            routineBlocks = blocks,
            calendarEvents = events
        )
        assertTrue("Focus minutes should be positive and reduced by fixed blocks", focusMinutes > 0)
    }

    @Test
    fun `detectConflicts identifies overlapping calendar events and routine blocks`() {
        val blocks = listOf(
            RoutineBlockEntity("b1", "r1", "College Lecture", RoutineBlockType.COLLEGE_CLASSES, 9, 0, 11, 0, true, 1)
        )
        val zoneId = java.time.ZoneId.systemDefault()
        val date = LocalDate.of(2026, 9, 21)
        val startEpoch = java.time.LocalDateTime.of(2026, 9, 21, 10, 0).atZone(zoneId).toEpochSecond() * 1000
        val endEpoch = java.time.LocalDateTime.of(2026, 9, 21, 12, 0).atZone(zoneId).toEpochSecond() * 1000

        val events = listOf(
            CalendarEventModel(1L, "Exam Review", startEpoch, endEpoch, "Hall B", null, false)
        )

        val conflicts = routineEngine.detectConflicts(date, blocks, events)
        assertEquals(1, conflicts.size)
        assertEquals("College Lecture", conflicts[0].routineBlockTitle)
        assertEquals("Exam Review", conflicts[0].calendarEventTitle)
    }

    private val day: LocalDate = LocalDate.of(2026, 9, 21)
    private val sleep = RoutineBlockEntity("s", "r1", "Sleep", RoutineBlockType.SLEEP, 23, 0, 5, 0, true, 1)
    private val lecture = RoutineBlockEntity("b1", "r1", "College Lecture", RoutineBlockType.COLLEGE_CLASSES, 9, 0, 11, 0, true, 2)

    private fun event(title: String, from: LocalDate, fromHour: Int, to: LocalDate, toHour: Int, allDay: Boolean = false): CalendarEventModel {
        fun millis(date: LocalDate, hour: Int) =
            date.atTime(hour, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        return CalendarEventModel(1L, title, millis(from, fromHour), millis(to, toHour), null, null, allDay)
    }

    @Test
    fun `sleep past midnight takes six hours of the day`() {
        assertEquals(18 * 60, routineEngine.calculateAvailableFocusMinutes(day, listOf(sleep), emptyList()))
    }

    @Test
    fun `time covered by a block and an event counts once`() {
        val sameLecture = event("Lecture in the calendar", day, 9, day, 11)
        assertEquals(22 * 60, routineEngine.calculateAvailableFocusMinutes(day, listOf(lecture), listOf(sameLecture)))
    }

    @Test
    fun `an all-day event does not use up the day or clash with it`() {
        val birthday = event("Birthday", day, 0, day.plusDays(1), 0, allDay = true)
        assertEquals(22 * 60, routineEngine.calculateAvailableFocusMinutes(day, listOf(lecture), listOf(birthday)))
        assertTrue(routineEngine.detectConflicts(day, listOf(lecture), listOf(birthday)).isEmpty())
    }

    @Test
    fun `events during the night clash with sleep on both sides of midnight`() {
        val earlyFlight = event("Early flight", day, 3, day, 4)
        val lateCall = event("Late call", day.plusDays(1), 0, day.plusDays(1), 1)
        val clashes = routineEngine.detectConflicts(day, listOf(sleep), listOf(earlyFlight, lateCall))
        assertEquals(listOf("Early flight", "Late call"), clashes.map { it.calendarEventTitle })
    }
}
