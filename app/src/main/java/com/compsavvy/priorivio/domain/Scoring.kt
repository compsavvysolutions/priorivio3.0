package com.compsavvy.priorivio.domain

import com.compsavvy.priorivio.data.TaskEntity
import com.compsavvy.priorivio.data.TaskStatus
import kotlin.math.roundToInt

object Scoring {
    fun defaultPoints(priority: Int) = when (priority) { 1 -> 50; 2 -> 35; 3 -> 20; 4 -> 10; else -> 5 }
    fun weightOf(t: TaskEntity) = t.committedWeight ?: defaultPoints(t.priority)

    fun priorityName(p: Int) = when (p) {
        1 -> "P1 Critical"; 2 -> "P2 High"; 3 -> "P3 Medium"; 4 -> "P4 Low"; else -> "P5 Optional"
    }

    data class Result(
        /** null = not enough data (nothing meaningful scheduled) */
        val score: Int?,
        val level: String,
        val components: List<Component>,
    )

    data class Component(val name: String, val baseWeight: Double, val value: Double?)

    fun level(score: Int?): String = when {
        score == null -> "Planned rest / not enough data"
        score >= 90 -> "Elite Performer"
        score >= 75 -> "Highly Productive"
        score >= 60 -> "Consistent Performer"
        score >= 40 -> "Developing"
        else -> "Improvement Opportunity"
    }

    /**
     * Productivity Score (0..100). Weights: priority-weighted completion 45, on-time 25,
     * focus target 15, planned completion rate 10, consistency 5. Metrics that do not
     * apply are dropped and their weight is redistributed proportionally.
     *
     * @param relevant tasks scheduled for (due in) or completed within the period
     */
    fun compute(
        relevant: List<TaskEntity>,
        focusMinutes: Int,
        focusTargetMinutes: Int,
        streakDays: Int,
        consistencyTargetDays: Int = 7,
    ): Result {
        val scoped = relevant.filter { it.status != TaskStatus.CANCELLED }
        if (scoped.isEmpty()) return Result(null, level(null), emptyList())

        val done = scoped.filter { it.isCompleted }
        val totalW = scoped.sumOf { weightOf(it) }.toDouble()
        val weighted = if (totalW > 0) done.sumOf { weightOf(it) } / totalW * 100 else null

        val withDue = done.filter { it.dueAt != null && it.completedAt != null }
        val onTime = if (withDue.isNotEmpty())
            withDue.count { it.completedAt!! <= it.dueAt!! }.toDouble() / withDue.size * 100 else null

        val focus = if (focusTargetMinutes > 0) minOf(100.0, focusMinutes.toDouble() / focusTargetMinutes * 100) else null
        val planned = done.size.toDouble() / scoped.size * 100
        val consistency = if (consistencyTargetDays > 0)
            minOf(100.0, streakDays.toDouble() / consistencyTargetDays * 100) else null

        val comps = listOf(
            Component("Priority-weighted completion", 45.0, weighted?.coerceIn(0.0, 100.0)),
            Component("On-time completion", 25.0, onTime?.coerceIn(0.0, 100.0)),
            Component("Focus target", 15.0, focus?.coerceIn(0.0, 100.0)),
            Component("Planned completion rate", 10.0, planned.coerceIn(0.0, 100.0)),
            Component("Consistency", 5.0, consistency?.coerceIn(0.0, 100.0)),
        )
        val active = comps.filter { it.value != null }
        val wSum = active.sumOf { it.baseWeight }
        val score = active.sumOf { it.value!! * it.baseWeight / wSum }.roundToInt().coerceIn(0, 100)
        return Result(score, level(score), comps)
    }

    fun suggestion(r: Result): String = when {
        r.score == null -> "Nothing scheduled yet. Add one meaningful task, or enjoy a planned rest day."
        r.components.firstOrNull { it.name == "On-time completion" }?.value?.let { it < 60 } == true ->
            "Try setting slightly later deadlines or smaller tasks so more work lands on time."
        r.components.firstOrNull { it.name == "Focus target" }?.value?.let { it < 50 } == true ->
            "A single 25-minute focus session would lift your score nicely."
        r.score >= 75 -> "Great rhythm. Keep your Power 3 realistic and protect your breaks."
        else -> "Start with your highest-priority task for a quick win."
    }
}
