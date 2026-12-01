package com.compsavvy.priorivio.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.compsavvy.priorivio.PriorivioApp
import com.compsavvy.priorivio.data.TaskEntity
import com.compsavvy.priorivio.data.TaskStatus
import com.compsavvy.priorivio.domain.Planner
import com.compsavvy.priorivio.domain.Scoring
import com.compsavvy.priorivio.domain.Stats
import com.compsavvy.priorivio.domain.VoiceIntent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class UiEvent(val message: String, val undoLabel: String? = null, val undo: (suspend () -> Unit)? = null)
class VoiceOutcome(val message: String, val goTo: Tab? = null)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as PriorivioApp).container
    private val repo = container.repository
    val prefs = container.prefs

    val tasks = repo.tasks.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val points = repo.totalPoints.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val ledger = repo.ledger.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val focus = repo.focusSessions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val energy = MutableStateFlow(prefs.energy)
    val theme = MutableStateFlow(prefs.theme)
    val capacity = MutableStateFlow(prefs.capacityMinutes)
    val focusGoal = MutableStateFlow(prefs.focusGoalMinutes)
    val quiet = MutableStateFlow(prefs.quietHours)
    val speak = MutableStateFlow(prefs.speakConfirmations)
    val voiceLang = MutableStateFlow(prefs.voiceLang)

    val events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val sharedText = MutableStateFlow<String?>(null)
    val openTasksRequest = MutableStateFlow(0)
    var pendingFocusMinutes by mutableStateOf<Int?>(null)

    // ---- settings ----
    fun setEnergy(v: Int) { prefs.energy = v; energy.value = v }
    fun setTheme(v: String) { prefs.theme = v; theme.value = v }
    fun setCapacity(v: Int) { prefs.capacityMinutes = v; capacity.value = v }
    fun setFocusGoal(v: Int) { prefs.focusGoalMinutes = v; focusGoal.value = v }
    fun setQuiet(v: Boolean) { prefs.quietHours = v; quiet.value = v }
    fun setSpeak(v: Boolean) { prefs.speakConfirmations = v; speak.value = v }
    fun setVoiceLang(v: String) { prefs.voiceLang = v; voiceLang.value = v }

    // ---- tasks ----
    fun saveTask(t: TaskEntity) = viewModelScope.launch { repo.save(t) }

    fun complete(t: TaskEntity) = viewModelScope.launch {
        val g = repo.complete(t.id)
        events.emit(UiEvent("Completed · +$g points", "Undo") { repo.reopen(t.id) })
    }

    fun reopen(t: TaskEntity) = viewModelScope.launch { repo.reopen(t.id) }

    fun delete(t: TaskEntity) = viewModelScope.launch {
        repo.delete(t)
        events.emit(UiEvent("Task deleted", "Undo") { repo.save(t) })
    }

    fun duplicate(t: TaskEntity) = viewModelScope.launch {
        repo.save(t.copy(id = java.util.UUID.randomUUID().toString(), title = t.title + " (copy)",
            status = TaskStatus.NOT_STARTED, completedAt = null, committedWeight = null, isPower3 = false))
    }

    fun setStatus(t: TaskEntity, status: String) = viewModelScope.launch {
        if (status == TaskStatus.COMPLETED) repo.complete(t.id) else repo.save(t.copy(status = status))
    }

    fun toggleLock(t: TaskEntity) = saveTask(t.copy(priorityLocked = !t.priorityLocked))

    fun togglePower3(t: TaskEntity) = viewModelScope.launch {
        val count = tasks.value.count { it.isPower3 && it.isOpen && it.id != t.id }
        if (!t.isPower3 && count >= 3) {
            events.emit(UiEvent("Today's Power 3 is full. Remove one first."))
        } else repo.save(t.copy(isPower3 = !t.isPower3))
    }

    fun seed() = viewModelScope.launch { repo.seedSample(); events.emit(UiEvent("Sample data added")) }
    fun wipe() = viewModelScope.launch { repo.wipeAll(); events.emit(UiEvent("All data deleted")) }

    // ---- focus ----
    val focusRunning get() = prefs.focusEndAt > 0L

    fun startFocus(minutes: Int, taskId: String?) {
        val now = System.currentTimeMillis()
        prefs.focusStartedAt = now
        prefs.focusEndAt = now + minutes * 60_000L
        prefs.focusMinutes = minutes
        prefs.focusTaskId = taskId
    }

    fun stopFocus() { prefs.focusEndAt = 0L; prefs.focusTaskId = null }

    /** Called by the timer UI when the countdown reaches zero (also after app restart). */
    fun finishFocus() = viewModelScope.launch {
        if (prefs.focusEndAt == 0L) return@launch
        val start = prefs.focusStartedAt; val mins = prefs.focusMinutes; val tid = prefs.focusTaskId
        stopFocus()
        repo.recordFocus(tid, start, mins)
        events.emit(UiEvent("Focus session complete · $mins min"))
    }

    // ---- voice ----
    fun executeVoice(intent: VoiceIntent): VoiceOutcome {
        val now = System.currentTimeMillis()
        val list = tasks.value
        return when (intent) {
            is VoiceIntent.AddTask -> {
                saveTask(TaskEntity(title = intent.title, priority = intent.priority, dueAt = intent.dueAt))
                VoiceOutcome("Added “${intent.title}”")
            }
            is VoiceIntent.Complete -> {
                val q = intent.query.lowercase().split(" ").filter { it.length > 1 }
                val scored = list.filter { it.isOpen }.map { t ->
                    t to q.count { w -> t.title.lowercase().contains(w) }
                }.filter { it.second > 0 }
                val top = scored.maxOfOrNull { it.second }
                val best = scored.filter { it.second == top }
                when {
                    best.isEmpty() -> VoiceOutcome("I couldn't find an open task matching “${intent.query}”.")
                    best.size > 1 -> VoiceOutcome("More than one task matches. Please be more specific, or complete it from the Tasks tab.")
                    else -> { complete(best[0].first); VoiceOutcome("Completed “${best[0].first.title}”") }
                }
            }
            VoiceIntent.ShowPending -> VoiceOutcome("${list.count { it.isOpen }} pending tasks.", Tab.TASKS)
            VoiceIntent.ShowScore -> {
                val s = Stats.forRange(list, focus.value, Planner.startOfDay(now), Planner.dayStart(now, 1), now,
                    focusGoal.value, Planner.streak(list, now))
                VoiceOutcome(s.result.score?.let { "Today's productivity score is $it. ${s.result.level}." }
                    ?: "No meaningful work scheduled today yet.")
            }
            VoiceIntent.NextAction -> {
                val n = Planner.nextBestAction(list, energy.value, now)
                VoiceOutcome(n?.let { "Next: ${it.task.title}. ${it.why}" } ?: "You have no open tasks.")
            }
            is VoiceIntent.StartFocus -> { pendingFocusMinutes = intent.minutes; VoiceOutcome("Ready for ${intent.minutes} minutes of focus.", Tab.FOCUS) }
            is VoiceIntent.Unknown -> VoiceOutcome("Sorry, I didn't catch that.")
        }
    }

    // ---- export ----
    fun csv(): String {
        fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
        fun d(l: Long?) = l?.let { fmt.format(java.util.Date(it)) } ?: ""
        val sb = StringBuilder("title,category,priority,status,due,completed,estimated_min,actual_min,impact\n")
        tasks.value.forEach {
            sb.append(esc(it.title)).append(',').append(esc(it.category)).append(',').append(Scoring.priorityName(it.priority)).append(',')
                .append(it.status).append(',').append(d(it.dueAt)).append(',').append(d(it.completedAt)).append(',')
                .append(it.estimatedMinutes).append(',').append(it.actualMinutes).append(',').append(it.impact).append('\n')
        }
        return sb.toString()
    }
}
