package com.compsavvy.priorivio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Filled.Home),
    TASKS("Tasks", Icons.Filled.Checklist),
    VOICE("Voice", Icons.Filled.Mic),
    ANALYTICS("Analytics", Icons.Filled.BarChart),
    MORE("More", Icons.Filled.MoreHoriz),
    FOCUS("Focus", Icons.Filled.Timer),
}

private val navTabs = listOf(Tab.HOME, Tab.TASKS, Tab.VOICE, Tab.ANALYTICS, Tab.MORE)

@Composable
fun PriorivioRoot(vm: MainViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME.name) }
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    val snack = remember { SnackbarHostState() }
    val current = Tab.valueOf(tab)

    fun go(t: Tab) {
        if (t == Tab.FOCUS) { tab = Tab.MORE.name; sub = "focus" } else { tab = t.name; sub = null }
    }

    BackHandler(enabled = sub != null || tab != Tab.HOME.name) {
        if (sub != null) sub = null else tab = Tab.HOME.name
    }
    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            val r = snack.showSnackbar(e.message, e.undoLabel, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) e.undo?.invoke()
        }
    }
    val openReq by vm.openTasksRequest.collectAsStateWithLifecycle()
    LaunchedEffect(openReq) { if (openReq > 0) go(Tab.TASKS) }
    val shared by vm.sharedText.collectAsStateWithLifecycle()
    LaunchedEffect(shared) { if (shared != null) go(Tab.TASKS) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        Scaffold(
            snackbarHost = { SnackbarHost(snack) },
            bottomBar = {
                if (!wide) NavigationBar {
                    navTabs.forEach { t -> NavItem(t, current == t || (t == Tab.MORE && current == Tab.FOCUS)) { go(t) } }
                }
            },
        ) { pad ->
            Row(Modifier.padding(pad).fillMaxSize()) {
                if (wide) NavigationRail(Modifier.fillMaxHeight()) {
                    Spacer(Modifier.weight(1f))
                    navTabs.forEach { t ->
                        NavigationRailItem(current == t, { go(t) }, { RailIcon(t) }, label = { Text(t.label) })
                    }
                    Spacer(Modifier.weight(1f))
                }
                Box(Modifier.weight(1f).fillMaxHeight().imePadding()) {
                    when (current) {
                        Tab.HOME -> HomeScreen(vm, ::go)
                        Tab.TASKS -> TasksScreen(vm)
                        Tab.VOICE -> VoiceScreen(vm, ::go)
                        Tab.ANALYTICS -> AnalyticsScreen(vm)
                        else -> MoreScreen(vm, sub, { sub = it })
                    }
                }
            }
        }
    }
}

@Composable
private fun RailIcon(t: Tab) {
    if (t == Tab.VOICE) Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
        Icon(t.icon, "Voice command", Modifier.padding(8.dp), tint = MaterialTheme.colorScheme.onPrimary)
    } else Icon(t.icon, t.label)
}

@Composable
private fun RowScope.NavItem(t: Tab, selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(selected, onClick, icon = { RailIcon(t) }, label = { Text(t.label) }, alwaysShowLabel = true)
}

@Composable
fun SubHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}
