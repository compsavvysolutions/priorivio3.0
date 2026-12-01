package com.compsavvy.priorivio

import com.compsavvy.priorivio.data.TaskEntity
import com.compsavvy.priorivio.data.TaskStatus
import com.compsavvy.priorivio.domain.Planner
import com.compsavvy.priorivio.domain.Scoring
import org.junit.Assert.*
import org.junit.Test

class ScoringTest {
    private fun done(p: Int, due: Long? = null, completed: Long = 1000L) =
        TaskEntity(title = "t", priority = p, dueAt = due, status = TaskStatus.COMPLETED, completedAt = completed)

    @Test fun noTasksMeansInsufficientData() {
        val r = Scoring.compute(emptyList(), 0, 0, 0)
        assertNull(r.score)
        assertEquals("Planned rest / not enough data", r.level)
    }

    @Test fun perfectDayScores100() {
        val r = Scoring.compute(listOf(done(1, due = 5000L)), 30, 30, 7)
        assertEquals(100, r.score)
        assertEquals("Elite Performer", r.level)
    }

    @Test fun inapplicableMetricsAreRedistributed() {
        val r = Scoring.compute(listOf(done(3)), 0, 0, 0, consistencyTargetDays = 0)
        assertEquals(100, r.score)
    }

    @Test fun priorityWeightingMatters() {
        val p1Open = TaskEntity(title = "a", priority = 1)
        val p5Done = done(5)
        val low = Scoring.compute(listOf(p1Open, p5Done), 0, 0, 0, 0).score!!
        val p5Open = TaskEntity(title = "b", priority = 5)
        val p1Done = done(1)
        val high = Scoring.compute(listOf(p5Open, p1Done), 0, 0, 0, 0).score!!
        assertTrue(high > low)
    }

    @Test fun latePenalisesOnTimeMetric() {
        val late = Scoring.compute(listOf(done(2, due = 500L, completed = 1000L)), 0, 0, 0, 0)
        val comp = late.components.first { it.name == "On-time completion" }
        assertEquals(0.0, comp.value!!, 0.001)
    }

    @Test fun committedWeightIsUsedInsteadOfCurrentPriority() {
        val t = done(5).copy(committedWeight = 50)
        assertEquals(50, Scoring.weightOf(t))
    }

    @Test fun levels() {
        assertEquals("Highly Productive", Scoring.level(80))
        assertEquals("Developing", Scoring.level(45))
        assertEquals("Improvement Opportunity", Scoring.level(10))
    }
}

class PlannerTest {
    private val now = 1_800_000_000_000L

    @Test fun nextBestActionPrefersOverdueCritical() {
        val a = TaskEntity(title = "low", priority = 4, dueAt = now + 100_000_000L)
        val b = TaskEntity(title = "critical overdue", priority = 1, dueAt = now - 1000L, energy = 2)
        val s = Planner.nextBestAction(listOf(a, b), energy = 2, now = now)!!
        assertEquals("critical overdue", s.task.title)
        assertTrue(s.why.contains("overdue"))
    }

    @Test fun lowEnergyAvoidsHighEnergyTasks() {
        val hard = TaskEntity(title = "hard", priority = 1, energy = 3)
        val easy = TaskEntity(title = "easy", priority = 4, energy = 1)
        assertEquals("easy", Planner.nextBestAction(listOf(hard, easy), 1, now)!!.task.title)
    }

    @Test fun streakCountsConsecutiveDays() {
        val day = Planner.startOfDay(now)
        val tasks = listOf(0, 1, 2).map { off ->
            TaskEntity(title = "x", status = TaskStatus.COMPLETED, completedAt = Planner.dayStart(day, -off) + 3_600_000L)
        }
        assertEquals(3, Planner.streak(tasks, now))
    }

    @Test fun eisenhower() {
        val urgentImportant = TaskEntity(title = "u", priority = 1, dueAt = now + 3_600_000L)
        assertEquals(Planner.Quadrant.DO, Planner.quadrant(urgentImportant, now))
        assertEquals(Planner.Quadrant.DROP, Planner.quadrant(TaskEntity(title = "n", priority = 5, impact = 1), now))
    }
}
