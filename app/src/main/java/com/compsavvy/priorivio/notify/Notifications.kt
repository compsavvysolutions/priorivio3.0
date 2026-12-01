package com.compsavvy.priorivio.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.compsavvy.priorivio.MainActivity
import com.compsavvy.priorivio.PriorivioApp
import com.compsavvy.priorivio.R
import com.compsavvy.priorivio.data.TaskEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

const val CHANNEL_ID = "priorivio_reminders"
const val EXTRA_TASK_ID = "task_id"
const val EXTRA_OFFSET = "offset_min"

fun createChannels(ctx: Context) {
    val ch = NotificationChannel(CHANNEL_ID, "Task reminders", NotificationManager.IMPORTANCE_HIGH)
    ch.description = "Priority-based task reminders"
    ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
}

class ReminderScheduler(private val ctx: Context) {
    private val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /** Default reminder offsets (minutes before due) per priority. */
    fun offsetsFor(priority: Int): List<Int> = when (priority) {
        1 -> listOf(1440, 60, 15, 0)
        2 -> listOf(1440, 60, 0)
        3 -> listOf(60, 0)
        4 -> listOf(0)
        else -> emptyList() // P5: only in the daily summary
    }

    private val allOffsets = listOf(1440, 60, 15, 0)

    private fun pi(taskId: String, offset: Int, flags: Int = 0): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java)
            .putExtra(EXTRA_TASK_ID, taskId).putExtra(EXTRA_OFFSET, offset)
        return PendingIntent.getBroadcast(ctx, "$taskId:$offset".hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT or flags)
    }

    fun schedule(task: TaskEntity) {
        cancel(task.id)
        val due = task.dueAt ?: return
        if (!task.isOpen) return
        val now = System.currentTimeMillis()
        offsetsFor(task.priority).forEach { m ->
            val at = due - m * 60_000L
            if (at > now) set(at, pi(task.id, m))
        }
    }

    fun snooze(taskId: String, minutes: Int) {
        set(System.currentTimeMillis() + minutes * 60_000L, pi(taskId, 100_000 + minutes))
    }

    fun cancel(taskId: String) {
        allOffsets.forEach { am.cancel(pi(taskId, it)) }
        listOf(5, 10, 15, 30, 60).forEach { am.cancel(pi(taskId, 100_000 + it)) }
        NotificationManagerCompat.from(ctx).cancel(taskId.hashCode())
    }

    private fun set(at: Long, pi: PendingIntent) {
        try {
            // Exact only if the user allowed it; otherwise a best-effort (inexact) alarm.
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms())
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val offset = intent.getIntExtra(EXTRA_OFFSET, 0)
        val pending = goAsync()
        val app = context.applicationContext as PriorivioApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val task = app.container.db.tasks().getById(id)
                if (task != null && task.isOpen) {
                    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    val quiet = app.container.prefs.quietHours && (hour >= 22 || hour < 7)
                    // Quiet hours: only critical (P1) reminders break through.
                    if (!quiet || task.priority == 1) show(context, task, offset)
                }
            } finally { pending.finish() }
        }
    }

    private fun show(ctx: Context, task: TaskEntity, offset: Int) {
        if (!NotificationManagerCompat.from(ctx).areNotificationsEnabled()) return
        val whenText = when {
            offset >= 100_000 -> "Snoozed reminder"
            offset == 0 -> "Due now"
            offset >= 1440 -> "Due tomorrow"
            offset >= 60 -> "Due in ${offset / 60} hour"
            else -> "Due in $offset min"
        }
        fun action(code: String, label: String, extra: Int = 0): NotificationCompat.Action {
            val i = Intent(ctx, ActionReceiver::class.java).setAction(code)
                .putExtra(EXTRA_TASK_ID, task.id).putExtra(EXTRA_OFFSET, extra)
            val p = PendingIntent.getBroadcast(ctx, "${task.id}:$code".hashCode(), i,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return NotificationCompat.Action(0, label, p)
        }
        val open = PendingIntent.getActivity(ctx, task.id.hashCode(),
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_TASK_ID, task.id)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(task.title)
            .setContentText("P${task.priority} · $whenText")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open).setAutoCancel(true)
            .addAction(action(ActionReceiver.COMPLETE, "Done"))
            .addAction(action(ActionReceiver.SNOOZE, "Snooze 10m", 10))
            .addAction(action(ActionReceiver.SNOOZE, "Snooze 1h", 60))
            .build()
        try { NotificationManagerCompat.from(ctx).notify(task.id.hashCode(), n) } catch (e: SecurityException) {}
    }
}

class ActionReceiver : BroadcastReceiver() {
    companion object { const val COMPLETE = "com.compsavvy.priorivio.COMPLETE"; const val SNOOZE = "com.compsavvy.priorivio.SNOOZE" }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_TASK_ID) ?: return
        val app = context.applicationContext as PriorivioApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    COMPLETE -> app.container.repository.complete(id)
                    SNOOZE -> {
                        app.container.scheduler.snooze(id, intent.getIntExtra(EXTRA_OFFSET, 10))
                        NotificationManagerCompat.from(context).cancel(id.hashCode())
                    }
                }
            } finally { pending.finish() }
        }
    }
}

/** Restores reminders after reboot, app update and time-zone change. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as PriorivioApp
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { app.container.repository.rescheduleAll() } finally { pending.finish() }
        }
    }
}
