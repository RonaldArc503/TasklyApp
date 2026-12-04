package com.ronaldcolocho.taskly.ui.screen.home

import com.ronaldcolocho.taskly.domain.model.reminder.Reminder
import com.ronaldcolocho.taskly.domain.model.reminder.Urgency
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HomeAgendaTest {
    private val today = LocalDate.of(2026, 12, 2)
    private val zone = ZoneId.systemDefault()
    private val now = atDay(0, 12)

    @Test
    fun selectsTheThreeClosestActiveRemindersUsingCalendarDatesAndSnoozes() {
        val agenda = homeAgenda(
            listOf(
                Reminder(id = "later", dueDate = atDay(9)),
                Reminder(id = "soon", dueDate = atDay(6)),
                Reminder(id = "expired", dueDate = atDay(0, 10), hasTime = true),
                Reminder(id = "done", dueDate = atDay(0, 14), isCompleted = true),
                Reminder(id = "snoozed", dueDate = atDay(-1), snoozedUntil = atDay(1)),
                Reminder(id = "today", dueDate = atDay(0)),
                Reminder(id = "undated")
            ),
            now
        )

        assertEquals(listOf("today", "snoozed", "soon"), agenda.map { it.id })
        assertEquals(listOf("Hoy", "Mañana", "6 días"), agenda.map { it.shortLabel })
        assertEquals("Vence mañana", agenda[1].dueLabel)
        assertEquals(Urgency.ORANGE, agenda[2].urgency)
    }

    private fun atDay(daysFromToday: Long, hour: Int = 0) =
        today.plusDays(daysFromToday).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
}
