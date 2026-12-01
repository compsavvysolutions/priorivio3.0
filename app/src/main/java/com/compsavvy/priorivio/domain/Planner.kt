package com.compsavvy.priorivio.domain

import com.compsavvy.priorivio.data.TaskEntity
import java.util.Calendar

object Planner {
    const val DAY = 86_400_000L

    fun startOfDay(ts: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Start of the day [offset] days from [ts] (DST-safe). */
    fun dayStart(ts: Long, offset: Int): Long = Calendar.getInstance().apply {
        timeInMillis = startOfDay(ts); add(Calendar.DAY_OF_YEAR, offset)
    }.timeInMillis

    fun isOverdue(t: TaskEntity, now: Long) = t.isOpen && t.dueAt != null && t.dueAt < now

    /** Tasks scheduled for, or completed during, [start, end). */
    fun relevantFor(tasks: List<TaskEntity>, start: Long, end: Long) = tasks.filter {
        (it.dueAt != null && it.dueAt in start until end) ||
            (it.completedAt != null && it.completedAt in start until end)
    }

    /** Consecutive days (ending today) with at least one completed task. Today may still be empty. */
    fun streak(tasks: List<TaskEntity>, now: Long): Int {
        val days = tasks.mapNotNull { it.completedAt }.map { startOfDay(it) }.toSet()
        var d = startOfDay(now)
        if (d !in days) d = dayStart(now, -1)
        var n = 0
        while (d in days) { n++; d = dayStart(d, -1) }
        return n
    }

    enum class Quadrant(val label: String) {
        DO("Urgent & Important"), PLAN("Important, Not Urgent"),
        DELEGATE("Urgent, Not Important"), DROP("Neither")
    }

    fun quadrant(t: TaskEntity, now: Long): Quadrant {
        val urgent = t.dueAt != null && t.dueAt - now <= DAY
        val important = t.priority <= 2 || t.impact >= 4
        return when {
            urgent && important -> Quadrant.DO
            important -> Quadrant.PLAN
            urgent -> Quadrant.DELEGATE
            else -> Quadrant.DROP
        }
    }

    data class Suggestion(val task: TaskEntity, val why: String)

    /** Next Best Action: priority + deadline + energy fit + impact. Always explains itself. */
    fun nextBestAction(tasks: List<TaskEntity>, energy: Int, now: Long): Suggestion? {
        val open = tasks.filter { it.isOpen }
        if (open.isEmpty()) return null
        val fit = open.filter { it.energy <= energy }.ifEmpty { open }
        val best = fit.maxByOrNull { t ->
            var s = (6 - t.priority) * 10.0 + t.impact * 2
            if (t.isPower3) s += 8
            t.dueAt?.let { d ->
                s += when {
                    d < now -> 25.0
                    d - now <= 3_600_000L * 3 -> 20.0
                    d - now <= DAY -> 12.0
                    else -> 0.0
                }
            }
            s
        } ?: return null
        val reasons = buildList {
            add(priorityName(best.priority))
            best.dueAt?.let { if (it < now) add("overdue") else if (it - now <= DAY) add("due within 24h") }
            if (best.isPower3) add("part of your Power 3")
            if (best.energy <= energy) add("fits your current energy") else add("no lower-energy task available")
        }
        return Suggestion(best, "Recommended because: " + reasons.joinToString(", ") + ".")
    }

    private fun priorityName(p: Int) = Scoring.priorityName(p)

    enum class Load(val label: String) { LIGHT("Light"), BALANCED("Balanced"), HEAVY("Too much") }

    /** Open work due today (plus overdue) versus declared capacity. */
    fun workload(tasks: List<TaskEntity>, now: Long, capacityMinutes: Int): Triple<Int, Int, Load> {
        val end = dayStart(now, 1)
        val minutes = tasks.filter { it.isOpen && (it.dueAt == null || it.dueAt < end) && (it.dueAt != null || it.isPower3) }
            .sumOf { it.estimatedMinutes }
        val ratio = if (capacityMinutes > 0) minutes.toDouble() / capacityMinutes else 0.0
        val load = when { ratio < 0.4 -> Load.LIGHT; ratio <= 0.9 -> Load.BALANCED; else -> Load.HEAVY }
        return Triple(minutes, capacityMinutes, load)
    }

    /** Priority Debt: overdue P1/P2 tasks and their remaining estimated minutes. */
    fun priorityDebt(tasks: List<TaskEntity>, now: Long): Pair<Int, Int> {
        val debt = tasks.filter { isOverdue(it, now) && it.priority <= 2 }
        return debt.size to debt.sumOf { it.estimatedMinutes }
    }
}
