package com.compsavvy.priorivio.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.compsavvy.priorivio.data.TaskEntity
import com.compsavvy.priorivio.domain.Planner
import com.compsavvy.priorivio.domain.Scoring
import java.text.SimpleDateFormat
import java.util.*

/** Centers content and caps width so phones and tablets both look intentional. */
@Composable
fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 860.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), content = content,
        )
    }
}

@Composable
fun SectionCard(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
fun ProgressRing(progress: Float, label: String, caption: String, size: Dp = 120.dp, color: Color = Cyan) {
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), tween(800), label = "ring")
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(size).semantics { contentDescription = "$caption $label" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(8.dp)) {
            val stroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
            val inset = 7.dp.toPx()
            val arcTopLeft = Offset(inset, inset)
            val arcSize = Size(this.size.width - 2 * inset, this.size.height - 2 * inset)
            drawArc(track, 0f, 360f, false, topLeft = arcTopLeft, size = arcSize, style = stroke)
            drawArc(Brush.sweepGradient(listOf(Cyan, Emerald, Cyan)), -90f, 360f * anim, false,
                topLeft = arcTopLeft, size = arcSize, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun BarChart(values: List<Float>, labels: List<String>, modifier: Modifier = Modifier, max: Float? = null) {
    val top = (max ?: (values.maxOrNull() ?: 1f)).coerceAtLeast(1f)
    val barColor = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            if (values.isEmpty()) return@Canvas
            val slot = size.width / values.size
            val w = slot * 0.6f
            values.forEachIndexed { i, v ->
                val x = i * slot + (slot - w) / 2
                drawRoundRect(track, Offset(x, 0f), Size(w, size.height), androidx.compose.ui.geometry.CornerRadius(8f))
                val h = size.height * (v / top).coerceIn(0f, 1f)
                drawRoundRect(barColor, Offset(x, size.height - h), Size(w, h), androidx.compose.ui.geometry.CornerRadius(8f))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
        }
    }
}

@Composable
fun PriorityDot(p: Int) = Box(Modifier.size(12.dp).clip(CircleShape).background(priorityColor(p)))

private val timeFmt get() = SimpleDateFormat("EEE d MMM, h:mm a", Locale.getDefault())
fun formatDue(ts: Long?) = ts?.let { timeFmt.format(Date(it)) } ?: "No deadline"

@Composable
fun TaskRow(
    t: TaskEntity, now: Long,
    onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
    onLock: () -> Unit, onPower3: () -> Unit, onDuplicate: () -> Unit, onStatus: (String) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val overdue = Planner.isOverdue(t, now)
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(t.isCompleted, { onToggle() }, modifier = Modifier.semantics { contentDescription = "Complete ${t.title}" })
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(t.title, fontWeight = FontWeight.SemiBold,
                    textDecoration = if (t.isCompleted) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PriorityDot(t.priority)
                    Text("P${t.priority} · ${t.category} · ${t.estimatedMinutes}m", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(if (overdue) "Overdue · ${formatDue(t.dueAt)}" else formatDue(t.dueAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (t.priorityLocked) Icon(Icons.Filled.Lock, "Priority locked", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            if (t.isPower3) Icon(Icons.Filled.Star, "Power 3", Modifier.size(18.dp), tint = Color(0xFFF59E0B))
            Box {
                IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, "More actions for ${t.title}") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Edit") }, { menu = false; onEdit() })
                    DropdownMenuItem({ Text(if (t.isPower3) "Remove from Power 3" else "Add to Power 3") }, { menu = false; onPower3() })
                    DropdownMenuItem({ Text(if (t.priorityLocked) "Unlock priority" else "Lock priority") }, { menu = false; onLock() })
                    if (t.isOpen) {
                        DropdownMenuItem({ Text("Mark In Progress") }, { menu = false; onStatus("IN_PROGRESS") })
                        DropdownMenuItem({ Text("Put On Hold") }, { menu = false; onStatus("ON_HOLD") })
                        DropdownMenuItem({ Text("Cancel task") }, { menu = false; onStatus("CANCELLED") })
                    }
                    DropdownMenuItem({ Text("Duplicate") }, { menu = false; onDuplicate() })
                    DropdownMenuItem({ Text("Delete") }, { menu = false; onDelete() })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskDialog(initial: TaskEntity?, onDismiss: () -> Unit, isNew: Boolean = initial == null, onSave: (TaskEntity) -> Unit) {
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var priority by remember { mutableIntStateOf(initial?.priority ?: 3) }
    var category by remember { mutableStateOf(initial?.category ?: "Work") }
    var minutes by remember { mutableIntStateOf(initial?.estimatedMinutes ?: 30) }
    var energy by remember { mutableIntStateOf(initial?.energy ?: 2) }
    var impact by remember { mutableIntStateOf(initial?.impact ?: 3) }
    var notes by remember { mutableStateOf(initial?.description ?: "") }
    var due by remember { mutableStateOf(initial?.dueAt) }
    val now = System.currentTimeMillis()
    fun at(dayOffset: Int, hour: Int) = Calendar.getInstance().apply {
        timeInMillis = Planner.dayStart(now, dayOffset); set(Calendar.HOUR_OF_DAY, hour)
    }.timeInMillis

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "New task" else "Edit task") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("What needs to be done?") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())
                Text("Priority", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { p -> FilterChip(priority == p, { priority = p }, { Text(Scoring.priorityName(p)) }) }
                }
                Text("Deadline", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(due == null, { due = null }, { Text("None") })
                    FilterChip(false, { due = now + 3_600_000L }, { Text("In 1 hour") })
                    FilterChip(false, { due = at(0, 18) }, { Text("Today 6 PM") })
                    FilterChip(false, { due = at(1, 10) }, { Text("Tomorrow 10 AM") })
                    FilterChip(false, { due = at(7, 10) }, { Text("Next week") })
                }
                if (due != null) Text(formatDue(due), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text("Estimated time", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 60, 120, 240).forEach { m -> FilterChip(minutes == m, { minutes = m }, { Text(if (m >= 60) "${m / 60}h" else "${m}m") }) }
                }
                Text("Category", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Work", "Personal", "Study", "Business").forEach { c -> FilterChip(category == c, { category = c }, { Text(c) }) }
                }
                Text("Energy needed", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "Low", 2 to "Moderate", 3 to "High").forEach { (v, l) -> FilterChip(energy == v, { energy = v }, { Text(l) }) }
                }
                Text("Impact (1–5)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { v -> FilterChip(impact == v, { impact = v }, { Text("$v") }) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                val base = initial ?: TaskEntity(title = title)
                // Keep the user's priority when locked; user edits here are always authoritative.
                onSave(base.copy(title = title.trim(), description = notes, priority = priority, category = category,
                    dueAt = due, estimatedMinutes = minutes, energy = energy, impact = impact))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
