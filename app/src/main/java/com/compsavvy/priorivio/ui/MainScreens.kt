package com.compsavvy.priorivio.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.compsavvy.priorivio.data.TaskEntity
import com.compsavvy.priorivio.domain.*
import java.text.SimpleDateFormat
import java.util.*

// ------------------------------------------------------------------ HOME
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: MainViewModel, go: (Tab) -> Unit) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val points by vm.points.collectAsStateWithLifecycle()
    val focus by vm.focus.collectAsStateWithLifecycle()
    val energy by vm.energy.collectAsStateWithLifecycle()
    val capacity by vm.capacity.collectAsStateWithLifecycle()
    val goal by vm.focusGoal.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val now = System.currentTimeMillis()
    var adding by remember { mutableStateOf(false) }

    val streak = Planner.streak(tasks, now)
    val today = Stats.forRange(tasks, focus, Planner.startOfDay(now), Planner.dayStart(now, 1), now, goal, streak)
    val next = Planner.nextBestAction(tasks, energy, now)
    val (loadMin, capMin, load) = Planner.workload(tasks, now, capacity)
    val (debtCount, debtMin) = Planner.priorityDebt(tasks, now)
    val dayStart = Planner.startOfDay(now)
    val power3 = tasks.filter { it.isPower3 && (it.isOpen || (it.completedAt ?: 0) >= dayStart) }.take(3)
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greeting = when { hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; else -> "Good evening" }

    ScreenColumn {
        Text(greeting, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date(now)),
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            SectionCard("Today's score", Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ProgressRing((today.result.score ?: 0) / 100f, today.result.score?.toString() ?: "–", "of 100")
                }
                Text(today.result.level, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            SectionCard("Progress", Modifier.weight(1f)) {
                Text("$points", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Emerald)
                Text("achievement points")
                Text("Level ${points / 100 + 1}", fontWeight = FontWeight.SemiBold)
                Text("🔥 $streak-day streak", style = MaterialTheme.typography.bodyMedium)
                Text("Done today: ${today.completed}/${today.planned}", style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text(Scoring.suggestion(today.result), color = MaterialTheme.colorScheme.onSurfaceVariant)

        SectionCard("Your energy right now") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "Low", 2 to "Moderate", 3 to "High").forEach { (v, l) ->
                    FilterChip(energy == v, { vm.setEnergy(v) }, { Text(l) })
                }
            }
        }

        SectionCard("Today's Power 3") {
            if (power3.isEmpty()) Text("Pick up to three tasks that matter most (Tasks → ⋮ → Add to Power 3).",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            power3.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(t.isCompleted, { if (t.isCompleted) vm.reopen(t) else { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.complete(t) } })
                    Text(t.title, Modifier.weight(1f))
                    PriorityDot(t.priority)
                }
            }
        }

        SectionCard("Next best action") {
            if (next == null) Text("Nothing pending. Enjoy the clear runway or add a task.")
            else {
                Text(next.task.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(next.why, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ vm.pendingFocusMinutes = 25; go(Tab.FOCUS) }) { Text("Focus 25 min") }
                    OutlinedButton({ vm.complete(next.task) }) { Text("Mark done") }
                }
            }
        }

        SectionCard("Workload meter · ${load.label}") {
            LinearProgressIndicator(progress = { (loadMin.toFloat() / capMin.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(10.dp),
                color = if (load == Planner.Load.HEAVY) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Text("$loadMin of $capMin min planned for today",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (load == Planner.Load.HEAVY) Text("Consider moving a low-priority task to tomorrow.")
        }

        if (debtCount > 0) SectionCard("Priority debt") {
            Text("$debtCount overdue high-priority task(s) · about ${debtMin} min of work remaining.")
            Text("Tackle the smallest one first. Nothing has been rescheduled automatically.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionCard("Pending by priority") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                (1..5).forEach { p ->
                    AssistChip({}, { Text("P$p · ${tasks.count { it.isOpen && it.priority == p }}") },
                        leadingIcon = { PriorityDot(p) })
                }
            }
        }

        SectionCard("Upcoming reminders") {
            val up = tasks.filter { it.isOpen && it.dueAt != null && it.dueAt >= now }.sortedBy { it.dueAt }.take(3)
            if (up.isEmpty()) Text("No upcoming deadlines.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            up.forEach { Text("• ${it.title} — ${formatDue(it.dueAt)}") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button({ adding = true }) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Quick add") }
            FilledTonalButton({ go(Tab.VOICE) }) { Icon(Icons.Filled.Mic, null); Spacer(Modifier.width(6.dp)); Text("Voice") }
            FilledTonalButton({ go(Tab.FOCUS) }) { Icon(Icons.Filled.Timer, null); Spacer(Modifier.width(6.dp)); Text("Focus") }
        }
    }
    if (adding) TaskDialog(null, { adding = false }) { vm.saveTask(it); adding = false }
}

// ------------------------------------------------------------------ TASKS
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(vm: MainViewModel) {
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val shared by vm.sharedText.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("Open") }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val now = System.currentTimeMillis()
    val end = Planner.dayStart(now, 1)

    val shown = tasks.filter { t ->
        when (filter) {
            "Open" -> t.isOpen
            "Today" -> t.isOpen && t.dueAt != null && t.dueAt < end
            "Overdue" -> Planner.isOverdue(t, now)
            "Done" -> t.isCompleted
            else -> true
        } && (query.isBlank() || t.title.contains(query, ignoreCase = true))
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 860.dp).fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                Text("Tasks", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 12.dp))
                OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Search tasks") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Open", "Today", "Overdue", "Done", "All").forEach { f -> FilterChip(filter == f, { filter = f }, { Text(f) }) }
                }
                Spacer(Modifier.height(8.dp))
                if (shown.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.TaskAlt, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("Nothing here yet", style = MaterialTheme.typography.titleMedium)
                            Text("Tap “Add task” to plan your next win.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(shown, key = { it.id }) { t ->
                        TaskRow(t, now,
                            onToggle = { if (t.isCompleted) vm.reopen(t) else { haptic.performHapticFeedback(HapticFeedbackType.LongPress); vm.complete(t) } },
                            onEdit = { editing = t }, onDelete = { vm.delete(t) }, onLock = { vm.toggleLock(t) },
                            onPower3 = { vm.togglePower3(t) }, onDuplicate = { vm.duplicate(t) }, onStatus = { vm.setStatus(t, it) })
                    }
                }
            }
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            ) {
                Icon(Icons.Filled.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("Add task")
            }
        }
    }
    if (adding) TaskDialog(null, { adding = false }) { vm.saveTask(it); adding = false }
    editing?.let { e -> TaskDialog(e, { editing = null }, isNew = false) { vm.saveTask(it); editing = null } }
    shared?.let { text ->
        TaskDialog(TaskEntity(title = text.take(120)), { vm.sharedText.value = null }, isNew = true) {
            vm.saveTask(it); vm.sharedText.value = null
        }
    }
}

// ------------------------------------------------------------------ VOICE
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceScreen(vm: MainViewModel, go: (Tab) -> Unit) {
    val ctx = LocalContext.current
    val lang by vm.voiceLang.collectAsStateWithLifecycle()
    val speak by vm.speak.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var langMenu by remember { mutableStateOf(false) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        val t = TextToSpeech(ctx) { }
        tts = t
        onDispose { t.shutdown() }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { text = it; result = null }
        }
    }
    fun listen() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your command")
        try { launcher.launch(i) } catch (e: ActivityNotFoundException) {
            result = "No speech service found on this device. You can type your command instead."
        }
    }

    val intent = if (text.isBlank()) null else VoiceParser.parse(text)
    val langName = VoiceParser.supportedLanguages.firstOrNull { it.second == lang }?.first ?: lang

    ScreenColumn {
        Text("Voice command", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Speak naturally in English, Hindi or Marathi — or type. You always confirm before anything happens.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)

        Box {
            OutlinedButton({ langMenu = true }) { Text("Language: $langName") }
            DropdownMenu(langMenu, { langMenu = false }) {
                VoiceParser.supportedLanguages.forEach { (n, c) ->
                    DropdownMenuItem({ Text(n) }, { vm.setVoiceLang(c); langMenu = false })
                }
            }
        }
        Text("Recognition uses your device's speech service; available languages depend on it.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            LargeFloatingActionButton({ listen() }, containerColor = MaterialTheme.colorScheme.primary) {
                Icon(Icons.Filled.Mic, "Start listening", Modifier.size(40.dp))
            }
        }
        OutlinedTextField(text, { text = it; result = null }, label = { Text("Or type a command") }, modifier = Modifier.fillMaxWidth(), minLines = 2)

        if (intent != null) SectionCard("I understood") {
            Text(describe(intent), style = MaterialTheme.typography.bodyLarge)
            if (intent is VoiceIntent.Unknown) Text("Try: “Add a high-priority meeting tomorrow at 10 AM”.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = intent !is VoiceIntent.Unknown, onClick = {
                    val o = vm.executeVoice(intent)
                    result = o.message
                    if (speak) {
                        tts?.language = Locale.forLanguageTag(lang)
                        tts?.speak(o.message, TextToSpeech.QUEUE_FLUSH, null, "priorivio")
                    }
                    text = ""
                    o.goTo?.let(go)
                }) { Text("Confirm") }
                OutlinedButton({ text = "" }) { Text("Cancel") }
            }
        }
        result?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(speak, { vm.setSpeak(it) })
            Spacer(Modifier.width(8.dp))
            Text("Speak confirmations aloud")
        }
        SectionCard("Examples") {
            listOf("Add a high-priority meeting tomorrow at 10 AM", "Remind me to call the client at 4 PM",
                "Complete my website design task", "Start a 25-minute focus session", "What should I do next?",
                "कल सुबह दस बजे मीटिंग का रिमाइंडर लगाओ", "उद्या सकाळी दहा वाजता मीटिंगची आठवण करून दे").forEach { ex ->
                TextButton({ text = ex }) { Text(ex) }
            }
        }
    }
}

private fun describe(i: VoiceIntent): String = when (i) {
    is VoiceIntent.AddTask -> "Add task “${i.title}” · ${Scoring.priorityName(i.priority)} · " +
        (i.dueAt?.let { formatDue(it) } ?: "no deadline")
    is VoiceIntent.Complete -> "Complete the task matching “${i.query}”"
    VoiceIntent.ShowPending -> "Show your pending tasks"
    VoiceIntent.ShowScore -> "Tell you today's productivity score"
    VoiceIntent.NextAction -> "Suggest your next best action"
    is VoiceIntent.StartFocus -> "Start a ${i.minutes}-minute focus session"
    is VoiceIntent.Unknown -> "I couldn't work out an action from that."
}
