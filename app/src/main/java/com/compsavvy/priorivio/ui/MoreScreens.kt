package com.compsavvy.priorivio.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compsavvy.priorivio.domain.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*

// ------------------------------------------------------------------ ANALYTICS
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalyticsScreen(vm: MainViewModel) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val focus by vm.focus.collectAsStateWithLifecycle()
    val ledger by vm.ledger.collectAsStateWithLifecycle()
    val goal by vm.focusGoal.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    var days by rememberSaveable { mutableIntStateOf(7) }
    val now = System.currentTimeMillis()
    val start = Planner.dayStart(now, -(days - 1))
    val end = Planner.dayStart(now, 1)
    val streak = Planner.streak(tasks, now)
    val stats = Stats.forRange(tasks, focus, start, end, now, goal, streak)
    val relevant = Planner.relevantFor(tasks, start, end)

    val perDay = (0 until days).map { i ->
        val s = Planner.dayStart(start, i); val e = Planner.dayStart(start, i + 1)
        s to Stats.forRange(tasks, focus, s, e, now, goal, streak)
    }
    val dayFmt = SimpleDateFormat(if (days <= 7) "EEE" else "d", Locale.getDefault())
    val labels = perDay.mapIndexed { i, (s, _) -> if (days <= 7 || i % 5 == 0) dayFmt.format(Date(s)) else "" }
    val pointsEarned = ledger.filter { it.createdAt in start until end }.sumOf { it.points }
    val bestDay = tasks.filter { it.completedAt != null && it.completedAt in start until end }
        .groupBy { SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(it.completedAt!!)) }
        .maxByOrNull { it.value.size }?.key

    ScreenColumn {
        Text("Analytics", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7 to "7 days", 30 to "30 days").forEach { (d, l) -> FilterChip(days == d, { days = d }, { Text(l) }) }
        }
        if (relevant.isEmpty()) {
            SectionCard { Text("Not enough data yet. Complete or schedule a few tasks and your report will appear here.") }
        } else {
            SectionCard("Productivity score") {
                Text(stats.result.score?.let { "$it / 100 · ${stats.result.level}" } ?: stats.result.level, style = MaterialTheme.typography.titleLarge)
                BarChart(perDay.map { (it.second.result.score ?: 0).toFloat() }, labels, max = 100f)
                Text(Scoring.suggestion(stats.result), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionCard("Tasks completed per day") {
                BarChart(perDay.map { it.second.completed.toFloat() }, labels)
            }
            SectionCard("Summary") {
                StatLine("Planned", "${stats.planned}")
                StatLine("Completed", "${stats.completed}")
                StatLine("Pending", "${stats.pending}")
                StatLine("Overdue", "${stats.overdue}")
                StatLine("Cancelled", "${stats.cancelled}")
                StatLine("On-time completion", stats.onTimePct?.let { "$it%" } ?: "n/a")
                StatLine("Estimated vs actual", "${stats.estimatedMinutes} / ${stats.actualMinutes} min")
                StatLine("Focus time", "${stats.focusMinutes} min")
                StatLine("Points earned", "$pointsEarned")
                StatLine("Current streak", "$streak days")
                StatLine("Most productive day", bestDay ?: "n/a")
            }
            SectionCard("How your score is calculated") {
                stats.result.components.forEach {
                    StatLine("${it.name} (${it.baseWeight.toInt()}%)", it.value?.let { v -> "${v.toInt()}%" } ?: "not applicable")
                }
                Text("Metrics that don't apply are left out and their weight is shared proportionally.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionCard("By priority") {
                (1..5).forEach { p ->
                    val grp = relevant.filter { it.priority == p && it.status != "CANCELLED" }
                    if (grp.isNotEmpty()) {
                        val done = grp.count { it.isCompleted }
                        Text("${Scoring.priorityName(p)} · $done/${grp.size}")
                        LinearProgressIndicator(progress = { done.toFloat() / grp.size }, Modifier.fillMaxWidth(), color = priorityColor(p))
                    }
                }
            }
            SectionCard("By category") {
                relevant.groupBy { it.category }.forEach { (c, grp) ->
                    val done = grp.count { it.isCompleted }
                    Text("$c · $done/${grp.size}")
                    LinearProgressIndicator(progress = { done.toFloat() / grp.size }, Modifier.fillMaxWidth())
                }
            }
        }
        Button({ shareText(ctx, "Priorivio task report (CSV)", vm.csv()) }) {
            Icon(Icons.Filled.Share, null); Spacer(Modifier.width(8.dp)); Text("Share CSV report")
        }
    }
}

@Composable
private fun StatLine(k: String, v: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(k, Modifier.weight(1f)); Text(v, fontWeight = FontWeight.SemiBold)
    }
}

fun shareText(ctx: Context, subject: String, body: String) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body)
    ctx.startActivity(Intent.createChooser(i, "Share report"))
}

// ------------------------------------------------------------------ MORE
@Composable
fun MoreScreen(vm: MainViewModel, sub: String?, setSub: (String?) -> Unit) {
    when (sub) {
        "focus" -> FocusScreen(vm) { setSub(null) }
        "matrix" -> MatrixScreen(vm) { setSub(null) }
        "achievements" -> AchievementsScreen(vm) { setSub(null) }
        "agenda" -> AgendaScreen(vm) { setSub(null) }
        "settings" -> SettingsScreen(vm) { setSub(null) }
        "about" -> AboutScreen { setSub(null) }
        else -> ScreenColumn {
            Text("More", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            listOf(
                Triple("focus", "Focus Zone", Icons.Filled.Timer),
                Triple("matrix", "Eisenhower Matrix", Icons.Filled.GridView),
                Triple("agenda", "Agenda", Icons.Filled.CalendarMonth),
                Triple("achievements", "Achievements & points", Icons.Filled.EmojiEvents),
                Triple("settings", "Settings & privacy", Icons.Filled.Settings),
                Triple("about", "About Compsavvy Solutions", Icons.Filled.Info),
            ).forEach { (key, label, icon) ->
                Card(Modifier.fillMaxWidth().clickable { setSub(key) }) {
                    ListItem({ Text(label) }, leadingContent = { Icon(icon, null) },
                        trailingContent = { Icon(Icons.Filled.ChevronRight, null) })
                }
            }
        }
    }
}

// ------------------------------------------------------------------ FOCUS
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusScreen(vm: MainViewModel, back: () -> Unit) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val sessions by vm.focus.collectAsStateWithLifecycle()
    val goal by vm.focusGoal.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var minutes by remember { mutableIntStateOf(vm.prefs.focusMinutes) }
    var taskId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(vm.pendingFocusMinutes) { vm.pendingFocusMinutes?.let { minutes = it; vm.pendingFocusMinutes = null } }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            val end = vm.prefs.focusEndAt
            if (end > 0 && now >= end) vm.finishFocus()
            delay(1000)
        }
    }
    val endAt = vm.prefs.focusEndAt
    val running = endAt > 0 && now < endAt
    val remaining = if (running) endAt - now else 0L
    val total = vm.prefs.focusMinutes * 60_000L
    val todayStart = Planner.startOfDay(now)
    val todayMin = sessions.filter { it.startedAt >= todayStart }.sumOf { it.minutes }

    Column {
        SubHeader("Focus Zone", back)
        ScreenColumn {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val secs = (if (running) remaining else minutes * 60_000L) / 1000
                ProgressRing(if (running && total > 0) 1f - remaining.toFloat() / total else 0f,
                    "%02d:%02d".format(secs / 60, secs % 60), if (running) "focusing" else "ready", size = 220.dp)
            }
            if (!running) {
                SectionCard("Session") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 25, 45, 60, 90).forEach { m -> FilterChip(minutes == m, { minutes = m }, { Text("$m min") }) }
                    }
                    Text("Working on (optional)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(taskId == null, { taskId = null }, { Text("No task") })
                        tasks.filter { it.isOpen }.take(6).forEach { t -> FilterChip(taskId == t.id, { taskId = t.id }, { Text(t.title, maxLines = 1) }) }
                    }
                    Button({ vm.startFocus(minutes, taskId); now = System.currentTimeMillis() }) {
                        Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Start focus")
                    }
                }
            } else {
                Text("Stay with one thing. Your session is saved even if you close the app.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton({ vm.stopFocus(); now = System.currentTimeMillis() }) {
                    Icon(Icons.Filled.Stop, null); Spacer(Modifier.width(6.dp)); Text("Stop (no credit)")
                }
            }
            SectionCard("Today") {
                LinearProgressIndicator(progress = { (todayMin.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(8.dp))
                Text("$todayMin of $goal focus minutes")
                val fmt = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault())
                sessions.take(5).forEach { Text("• ${it.minutes} min · ${fmt.format(Date(it.startedAt))}", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

// ------------------------------------------------------------------ MATRIX
@Composable
fun MatrixScreen(vm: MainViewModel, back: () -> Unit) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val groups = tasks.filter { it.isOpen }.groupBy { Planner.quadrant(it, now) }
    Column {
        SubHeader("Eisenhower Matrix", back)
        ScreenColumn {
            listOf(listOf(Planner.Quadrant.DO, Planner.Quadrant.PLAN), listOf(Planner.Quadrant.DELEGATE, Planner.Quadrant.DROP)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
                    row.forEach { q ->
                        SectionCard(q.label, Modifier.weight(1f).fillMaxHeight()) {
                            val list = groups[q].orEmpty()
                            if (list.isEmpty()) Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            list.take(6).forEach { Text("• ${it.title}", style = MaterialTheme.typography.bodyMedium) }
                            if (list.size > 6) Text("+${list.size - 6} more", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            Text("Urgent = due within 24h or overdue. Important = P1/P2 or impact 4–5.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ------------------------------------------------------------------ ACHIEVEMENTS
@Composable
fun AchievementsScreen(vm: MainViewModel, back: () -> Unit) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val points by vm.points.collectAsStateWithLifecycle()
    val ledger by vm.ledger.collectAsStateWithLifecycle()
    val focus by vm.focus.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val done = tasks.filter { it.isCompleted }
    val streak = Planner.streak(tasks, now)
    val badges = listOf(
        Triple("First Step", "Complete your first task", done.isNotEmpty()),
        Triple("Priority Master", "Complete 5 P1/P2 tasks", done.count { it.priority <= 2 } >= 5),
        Triple("Early Finisher", "Finish 3 tasks before their deadline", done.count { it.dueAt != null && it.completedAt != null && it.completedAt <= it.dueAt } >= 3),
        Triple("Focus Champion", "Complete 5 focus sessions", focus.size >= 5),
        Triple("Seven-Day Warrior", "7-day completion streak", streak >= 7),
        Triple("Productivity Pro", "Earn 500 points", points >= 500),
    )
    Column {
        SubHeader("Achievements", back)
        ScreenColumn {
            SectionCard("Level ${points / 100 + 1}") {
                Text("$points points", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Emerald)
                LinearProgressIndicator(progress = { (points % 100) / 100f }, Modifier.fillMaxWidth().height(8.dp))
                Text("${100 - points % 100} points to the next level", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionCard("Badges") {
                badges.forEach { (n, d, ok) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (ok) Icons.Filled.EmojiEvents else Icons.Filled.Lock, null,
                            tint = if (ok) Emerald else MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Column { Text(n, fontWeight = FontWeight.SemiBold); Text(d, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
            SectionCard("Points ledger") {
                if (ledger.isEmpty()) Text("No points yet.")
                val fmt = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault())
                ledger.take(25).forEach {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) { Text(it.reason, style = MaterialTheme.typography.bodyMedium); Text(fmt.format(Date(it.createdAt)), style = MaterialTheme.typography.labelSmall) }
                        Text(if (it.points > 0) "+${it.points}" else "${it.points}", fontWeight = FontWeight.Bold,
                            color = if (it.points > 0) Emerald else MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ AGENDA
@Composable
fun AgendaScreen(vm: MainViewModel, back: () -> Unit) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val fmt = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault())
    val grouped = tasks.filter { it.isOpen && it.dueAt != null }.sortedBy { it.dueAt }
        .groupBy { Planner.startOfDay(it.dueAt!!) }
    Column {
        SubHeader("Agenda", back)
        ScreenColumn {
            if (grouped.isEmpty()) SectionCard { Text("No scheduled tasks. Add a deadline to see it here.") }
            grouped.forEach { (day, list) ->
                SectionCard(fmt.format(Date(day))) {
                    val t = SimpleDateFormat("h:mm a", Locale.getDefault())
                    list.forEach { Text("${t.format(Date(it.dueAt!!))}  ·  ${it.title}  (P${it.priority})") }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ SETTINGS
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel, back: () -> Unit) {
    val ctx = LocalContext.current
    val theme by vm.theme.collectAsStateWithLifecycle()
    val cap by vm.capacity.collectAsStateWithLifecycle()
    val goal by vm.focusGoal.collectAsStateWithLifecycle()
    val quiet by vm.quiet.collectAsStateWithLifecycle()
    var confirmWipe by remember { mutableStateOf(false) }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column {
        SubHeader("Settings & privacy", back)
        ScreenColumn {
            SectionCard("Theme") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SYSTEM" to "System", "LIGHT" to "Light", "DARK" to "Dark").forEach { (k, l) -> FilterChip(theme == k, { vm.setTheme(k) }, { Text(l) }) }
                }
            }
            SectionCard("Daily capacity") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(240, 360, 480).forEach { m -> FilterChip(cap == m, { vm.setCapacity(m) }, { Text("${m / 60}h") }) }
                }
                Text("Used by the workload meter.", style = MaterialTheme.typography.labelSmall)
            }
            SectionCard("Daily focus goal") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 60, 90, 120).forEach { m -> FilterChip(goal == m, { vm.setFocusGoal(m) }, { Text("$m min") }) }
                }
            }
            SectionCard("Notifications") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(quiet, { vm.setQuiet(it) }); Spacer(Modifier.width(8.dp))
                    Text("Quiet hours 10 PM–7 AM (only P1 Critical breaks through)")
                }
                if (Build.VERSION.SDK_INT >= 33)
                    OutlinedButton({ notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notifications") }
                if (Build.VERSION.SDK_INT >= 31)
                    OutlinedButton({ ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))) }) {
                        Text("Allow exact alarms")
                    }
                Text("Android may delay reminders under battery optimisation or Doze. Exact delivery cannot be guaranteed.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionCard("Your data") {
                Text("All data is stored on this device only. Nothing is uploaded and no voice audio is saved by Priorivio.")
                OutlinedButton({ shareText(ctx, "Priorivio export (CSV)", vm.csv()) }) { Text("Export tasks (CSV)") }
                OutlinedButton({ vm.seed() }) { Text("Load sample data") }
                Button({ confirmWipe = true }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Delete all data") }
            }
        }
    }
    if (confirmWipe) AlertDialog(
        onDismissRequest = { confirmWipe = false },
        title = { Text("Delete all data?") },
        text = { Text("This permanently removes every task, point and focus session on this device.") },
        confirmButton = { TextButton({ vm.wipe(); confirmWipe = false }) { Text("Delete") } },
        dismissButton = { TextButton({ confirmWipe = false }) { Text("Cancel") } },
    )
}

@Composable
fun AboutScreen(back: () -> Unit) {
    Column {
        SubHeader("About", back)
        ScreenColumn {
            SectionCard("PRIORIVIO") {
                Text("Prioritize Smart. Achieve More.", fontWeight = FontWeight.SemiBold)
                Text("A product by Compsavvy Solutions · version 1.0.0")
                Text("Offline-first. Your priorities always stay under your control.")
            }
        }
    }
}
