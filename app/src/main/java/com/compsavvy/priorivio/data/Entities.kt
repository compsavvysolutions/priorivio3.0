package com.compsavvy.priorivio.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

object TaskStatus {
    const val NOT_STARTED = "NOT_STARTED"
    const val IN_PROGRESS = "IN_PROGRESS"
    const val ON_HOLD = "ON_HOLD"
    const val COMPLETED = "COMPLETED"
    const val CANCELLED = "CANCELLED"
}

@Entity(tableName = "tasks", indices = [Index("status"), Index("dueAt")])
data class TaskEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val category: String = "Personal",
    /** 1 (P1 Critical) .. 5 (P5 Optional) */
    val priority: Int = 3,
    /** When true, automated suggestions must never change this priority. */
    val priorityLocked: Boolean = false,
    val dueAt: Long? = null,
    val estimatedMinutes: Int = 30,
    val actualMinutes: Int = 0,
    val status: String = TaskStatus.NOT_STARTED,
    /** 1..5 business/personal/educational impact */
    val impact: Int = 3,
    /** Energy required: 1 low, 2 moderate, 3 high */
    val energy: Int = 2,
    val isPower3: Boolean = false,
    /** Points weight frozen when the task entered the committed plan (anti-manipulation). */
    val committedWeight: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val archived: Boolean = false,
) {
    val isOpen get() = status != TaskStatus.COMPLETED && status != TaskStatus.CANCELLED
    val isCompleted get() = status == TaskStatus.COMPLETED
}

/** Append-only points ledger. Reversals are stored as negative rows. */
@Entity(tableName = "point_tx", indices = [Index("key")])
data class PointTxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Idempotency key, e.g. TASK:<id>, POWER3:<yyyyMMdd>, FOCUS:<id> */
    val key: String,
    val reason: String,
    val points: Int,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "focus_sessions", indices = [Index("startedAt")])
data class FocusSessionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val taskId: String? = null,
    val startedAt: Long,
    val minutes: Int,
)
