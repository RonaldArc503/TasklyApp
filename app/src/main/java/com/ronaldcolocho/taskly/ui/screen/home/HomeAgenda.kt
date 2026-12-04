package com.ronaldcolocho.taskly.ui.screen.home

import com.ronaldcolocho.taskly.domain.model.reminder.Reminder
import com.ronaldcolocho.taskly.domain.model.reminder.Urgency
import com.ronaldcolocho.taskly.domain.model.reminder.calendarDaysUntil
import com.ronaldcolocho.taskly.domain.model.reminder.urgencyFor
import com.ronaldcolocho.taskly.domain.model.reminder.urgencyLabel

internal data class HomeReminder(
    val id: String,
    val title: String,
    val urgency: Urgency,
    val dueLabel: String,
    val shortLabel: String
)

internal fun homeAgenda(reminders: List<Reminder>, now: Long): List<HomeReminder> =
    reminders.asSequence()
        .filterNot(Reminder::isCompleted)
        .sortedBy(Reminder::homeDueDate)
        .mapNotNull { reminder ->
            val date = reminder.homeDueDate
            val hasTime = reminder.hasTime || reminder.snoozedUntil > 0
            val urgency = urgencyFor(date, hasTime, now)
            if (urgency == Urgency.NONE || urgency == Urgency.OVERDUE) return@mapNotNull null
            val days = calendarDaysUntil(date, now)
            HomeReminder(
                reminder.id,
                reminder.title.ifBlank { "Recordatorio" },
                urgency,
                urgencyLabel(date, hasTime, now),
                when (days) {
                    0 -> "Hoy"
                    1 -> "Mañana"
                    else -> "$days días"
                }
            )
        }
        .take(3)
        .toList()

private val Reminder.homeDueDate: Long get() = snoozedUntil.takeIf { it > 0 } ?: dueDate
