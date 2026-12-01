package com.compsavvy.priorivio.domain

import com.compsavvy.priorivio.data.FocusSessionEntity
import com.compsavvy.priorivio.data.TaskEntity
import com.compsavvy.priorivio.data.TaskStatus

data class PeriodStats(
    val planned: Int,
    val completed: Int,
    val pending: Int,
    val overdue: Int,
    val cancelled: Int,
    val onTimePct: Int?,
    val estimatedMinutes: Int,
    val actualMinutes: Int,
    val focusMinutes: Int,
    val result: Scoring.Result,
)

object Stats {
    fun forRange(
        tasks: List<TaskEntity>,
        focus: List<FocusSessionEntity>,
        start: Long,
        end: Long,
        now: Long,
        focusGoalPerDay: Int,
        streakDays: Int,
    ): PeriodStats {
        val relevant = Planner.relevantFor(tasks, start, end)
        val active = relevant.filter { it.status != TaskStatus.CANCELLED }
        val done = active.filter { it.isCompleted }
        val withDue = done.filter { it.dueAt != null && it.completedAt != null }
        val onTime = if (withDue.isEmpty()) null
        else (withDue.count { it.completedAt!! <= it.dueAt!! } * 100 / withDue.size)
        val focusMin = focus.filter { it.startedAt in start until end }.sumOf { it.minutes }
        val days = ((end - start) / Planner.DAY).toInt().coerceAtLeast(1)
        return PeriodStats(
            planned = active.size,
            completed = done.size,
            pending = active.count { it.isOpen },
            overdue = active.count { Planner.isOverdue(it, now) },
            cancelled = relevant.size - active.size,
            onTimePct = onTime,
            estimatedMinutes = active.sumOf { it.estimatedMinutes },
            actualMinutes = done.sumOf { it.actualMinutes },
            focusMinutes = focusMin,
            result = Scoring.compute(relevant, focusMin, focusGoalPerDay * days, streakDays),
        )
    }
}
