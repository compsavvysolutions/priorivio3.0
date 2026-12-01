package com.compsavvy.priorivio.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.compsavvy.priorivio.domain.Planner
import com.compsavvy.priorivio.domain.Scoring
import com.compsavvy.priorivio.notify.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class AppContainer(ctx: Context) {
    val db: AppDatabase = Room.databaseBuilder(ctx, AppDatabase::class.java, "priorivio.db").build()
    val prefs = Prefs(ctx)
    val scheduler = ReminderScheduler(ctx)
    val repository = Repository(db, scheduler)
}

class Repository(private val db: AppDatabase, private val scheduler: ReminderScheduler) {
    val tasks = db.tasks().observeAll()
    val totalPoints = db.points().observeTotal()
    val ledger = db.points().observeAll()
    val focusSessions = db.focus().observeAll()

    private fun dayKey(ts: Long) = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(ts))

    suspend fun save(task: TaskEntity) {
        val now = System.currentTimeMillis()
        var t = task.copy(updatedAt = now)
        // Freeze the points weight once the task is part of today's committed plan.
        val dueToday = t.dueAt != null && t.dueAt < Planner.dayStart(now, 1)
        if (t.committedWeight == null && (dueToday || t.isPower3)) t = t.copy(committedWeight = Scoring.defaultPoints(t.priority))
        db.tasks().upsert(t)
        if (t.isOpen) scheduler.schedule(t) else scheduler.cancel(t.id)
    }

    suspend fun delete(task: TaskEntity) {
        scheduler.cancel(task.id)
        db.tasks().delete(task)
    }

    /** Idempotent: points are only granted if the task key has no net points yet. */
    suspend fun complete(id: String): Int = db.withTransaction {
        val t = db.tasks().getById(id) ?: return@withTransaction 0
        if (t.isCompleted) return@withTransaction 0
        val now = System.currentTimeMillis()
        db.tasks().upsert(t.copy(status = TaskStatus.COMPLETED, completedAt = now, updatedAt = now))
        scheduler.cancel(id)
        var gained = 0
        val key = "TASK:$id"
        if (db.points().netForKey(key) <= 0) {
            val base = t.committedWeight ?: Scoring.defaultPoints(t.priority)
            db.points().insert(PointTxEntity(key = key, reason = "Completed: ${t.title}", points = base))
            gained += base
            if (t.dueAt != null && now <= t.dueAt) {
                db.points().insert(PointTxEntity(key = key, reason = "Early finish bonus: ${t.title}", points = 10))
                gained += 10
            }
        }
        // Power 3 bonus, once per day
        val dayStart = Planner.dayStart(now, 0)
        val p3Key = "POWER3:${dayKey(now)}"
        if (t.isPower3 && db.points().netForKey(p3Key) <= 0) {
            val p3 = currentPower3(dayStart)
            if (p3.isNotEmpty() && p3.all { it.isCompleted }) {
                db.points().insert(PointTxEntity(key = p3Key, reason = "Completed all of Today's Power 3", points = 25))
                gained += 25
            }
        }
        gained
    }

    private suspend fun currentPower3(dayStart: Long): List<TaskEntity> {
        // Power 3 tasks that are completed today or still open
        return db.tasks().allPower3().filter { it.isOpen || (it.completedAt ?: 0) >= dayStart }
    }

    suspend fun reopen(id: String) = db.withTransaction {
        val t = db.tasks().getById(id) ?: return@withTransaction
        val now = System.currentTimeMillis()
        val reopened = t.copy(status = TaskStatus.NOT_STARTED, completedAt = null, updatedAt = now)
        db.tasks().upsert(reopened)
        val net = db.points().netForKey("TASK:$id")
        if (net > 0) db.points().insert(PointTxEntity(key = "TASK:$id", reason = "Reversed (reopened): ${t.title}", points = -net))
        if (t.isPower3) {
            val k = "POWER3:${dayKey(now)}"
            val n = db.points().netForKey(k)
            if (n > 0) db.points().insert(PointTxEntity(key = k, reason = "Reversed Power 3 bonus", points = -n))
        }
        scheduler.schedule(reopened)
    }

    suspend fun recordFocus(taskId: String?, startedAt: Long, minutes: Int) = db.withTransaction {
        val s = FocusSessionEntity(taskId = taskId, startedAt = startedAt, minutes = minutes)
        db.focus().insert(s)
        if (minutes >= 10) db.points().insert(PointTxEntity(key = "FOCUS:${s.id}", reason = "Focus session ($minutes min)", points = 5))
        taskId?.let { id -> db.tasks().getById(id)?.let { db.tasks().upsert(it.copy(actualMinutes = it.actualMinutes + minutes)) } }
    }

    suspend fun rescheduleAll() = db.tasks().openWithDue().forEach { scheduler.schedule(it) }

    suspend fun wipeAll() = withContext(Dispatchers.IO) {
        db.tasks().openWithDue().forEach { scheduler.cancel(it.id) }
        db.clearAllTables()
    }

    suspend fun seedSample() {
        val now = System.currentTimeMillis()
        val h = 3_600_000L
        listOf(
            TaskEntity(title = "Prepare client proposal", category = "Work", priority = 1, dueAt = now + 5 * h, estimatedMinutes = 90, impact = 5, energy = 3, isPower3 = true),
            TaskEntity(title = "Team stand-up notes", category = "Work", priority = 3, dueAt = now + 2 * h, estimatedMinutes = 15, impact = 2, energy = 1),
            TaskEntity(title = "Revise chapter 4", category = "Study", priority = 2, dueAt = now + 26 * h, estimatedMinutes = 60, impact = 4, energy = 2, isPower3 = true),
            TaskEntity(title = "Evening walk", category = "Personal", priority = 5, dueAt = now + 9 * h, estimatedMinutes = 30, impact = 2, energy = 1),
            TaskEntity(title = "Pay electricity bill", category = "Personal", priority = 2, dueAt = now - 3 * h, estimatedMinutes = 10, impact = 3, energy = 1),
        ).forEach { save(it.copy(id = UUID.randomUUID().toString())) }
    }
}
