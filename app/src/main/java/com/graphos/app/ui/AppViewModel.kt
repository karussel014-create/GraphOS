package com.graphos.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.graphos.app.data.AppContainer
import com.graphos.app.data.AppKind
import com.graphos.app.data.DesktopNotification
import com.graphos.app.data.GraphOSSettings
import com.graphos.app.data.RuntimeState
import com.graphos.app.data.TaskRecord
import com.graphos.app.data.WindowState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class AppViewModel(private val container: AppContainer) : ViewModel() {
    val settings: StateFlow<GraphOSSettings> = container.settingsStore.flow.stateIn(
        viewModelScope, SharingStarted.Eagerly, GraphOSSettings()
    )

    private val _runtimeState = MutableStateFlow(RuntimeState())
    val runtimeState: StateFlow<RuntimeState> = _runtimeState.asStateFlow()

    private val _windows = MutableStateFlow<List<WindowState>>(emptyList())
    val windows: StateFlow<List<WindowState>> = _windows.asStateFlow()

    private val _notifications = MutableStateFlow<List<DesktopNotification>>(emptyList())
    val notifications: StateFlow<List<DesktopNotification>> = _notifications.asStateFlow()

    private val _tasks = MutableStateFlow<List<TaskRecord>>(emptyList())
    val tasks: StateFlow<List<TaskRecord>> = _tasks.asStateFlow()

    private val _launcherOpen = MutableStateFlow(false)
    val launcherOpen: StateFlow<Boolean> = _launcherOpen.asStateFlow()

    private val _showOnboarding = MutableStateFlow<Boolean?>(null)
    val showOnboarding: StateFlow<Boolean?> = _showOnboarding.asStateFlow()

    private var zCounter = 10

    init {
        viewModelScope.launch {
            container.settingsStore.flow.collect { s ->
                if (_showOnboarding.value == null) _showOnboarding.value = !s.onboardingComplete
            }
        }
        refreshRuntimeState()
    }

    fun refreshRuntimeState() {
        viewModelScope.launch {
            _runtimeState.value = container.runtimeManager.detectRuntime()
        }
    }

    fun updateSettings(transform: (GraphOSSettings) -> GraphOSSettings) {
        viewModelScope.launch { container.settingsStore.update(transform) }
    }

    fun completeOnboarding(desktopOnly: Boolean) {
        viewModelScope.launch {
            container.settingsStore.update { it.copy(onboardingComplete = true, desktopModeOnly = desktopOnly) }
            _showOnboarding.value = false
            notify("Welcome to GraphOS", if (desktopOnly) "Desktop-only mode enabled. You can install Ubuntu later from Runtime Manager." else "You can install Ubuntu runtime from Runtime Manager.")
        }
    }

    fun openApp(app: AppKind, workspace: Int = settings.value.activeWorkspace) {
        if (app == AppKind.LAUNCHER) {
            _launcherOpen.value = true
            return
        }
        markRecent(app)
        val existing = _windows.value.firstOrNull { it.app == app && it.workspace == workspace && !it.isMinimized }
        if (existing != null) {
            focusWindow(existing.id)
            _launcherOpen.value = false
            return
        }
        val minimized = _windows.value.firstOrNull { it.app == app && it.workspace == workspace && it.isMinimized }
        if (minimized != null) {
            _windows.update { list ->
                list.map { if (it.id == minimized.id) it.copy(isMinimized = false, isFocused = true, zIndex = ++zCounter) else it.copy(isFocused = false) }
            }
            _launcherOpen.value = false
            return
        }
        val offset = (_windows.value.size % 6) * 28f
        val w = WindowState(
            id = UUID.randomUUID().toString(),
            app = app,
            title = app.label,
            workspace = workspace,
            x = 40f + offset,
            y = 70f + offset,
            width = 860f,
            height = 560f,
            zIndex = ++zCounter,
            isFocused = true
        )
        _windows.update { list -> list.map { it.copy(isFocused = false) } + w }
        _launcherOpen.value = false
    }

    private fun markRecent(app: AppKind) {
        viewModelScope.launch {
            container.settingsStore.update { s ->
                val next = (listOf(app.id) + s.recentApps.filterNot { it == app.id }).take(8)
                s.copy(recentApps = next)
            }
        }
    }

    fun toggleFavorite(app: AppKind) {
        viewModelScope.launch {
            container.settingsStore.update { s ->
                val favs = s.favoriteApps.toMutableList()
                if (favs.contains(app.id)) favs.remove(app.id) else favs.add(app.id)
                s.copy(favoriteApps = favs)
            }
        }
    }

    fun pinApp(app: AppKind) {
        viewModelScope.launch {
            container.settingsStore.update { s ->
                val pins = s.pinnedApps.toMutableList()
                if (pins.contains(app.id)) pins.remove(app.id) else pins.add(app.id)
                s.copy(pinnedApps = pins)
            }
        }
    }

    fun toggleLauncher() { _launcherOpen.update { !it } }
    fun closeLauncher() { _launcherOpen.value = false }

    fun focusWindow(id: String) {
        _windows.update { list ->
            list.map { if (it.id == id) it.copy(isFocused = true, isMinimized = false, zIndex = ++zCounter) else it.copy(isFocused = false) }
        }
    }

    fun closeWindow(id: String) { _windows.update { it.filterNot { w -> w.id == id } } }

    fun minimizeWindow(id: String) {
        _windows.update { list ->
            list.map { if (it.id == id) it.copy(isMinimized = true, isFocused = false) else it }
        }
    }

    fun toggleMaximize(id: String, maxW: Float, maxH: Float) {
        _windows.update { list ->
            list.map { w ->
                if (w.id != id) w else if (w.isMaximized) {
                    w.copy(isMaximized = false, x = w.restoreX, y = w.restoreY, width = w.restoreWidth, height = w.restoreHeight, isFocused = true, zIndex = ++zCounter)
                } else {
                    w.copy(isMaximized = true, restoreX = w.x, restoreY = w.y, restoreWidth = w.width, restoreHeight = w.height, x = 0f, y = 0f, width = maxW, height = maxH, isFocused = true, zIndex = ++zCounter)
                }
            }.map { if (it.id == id) it else it.copy(isFocused = false) }
        }
    }

    fun moveWindow(id: String, dx: Float, dy: Float, boundsW: Float, boundsH: Float) {
        _windows.update { list ->
            list.map { w ->
                if (w.id != id || w.isMaximized) w else {
                    val nx = (w.x + dx).coerceIn(-w.width + 120f, (boundsW - 80f).coerceAtLeast(0f))
                    val ny = (w.y + dy).coerceIn(0f, (boundsH - 60f).coerceAtLeast(0f))
                    w.copy(x = nx, y = ny)
                }
            }
        }
    }

    fun resizeWindow(id: String, dw: Float, dh: Float, boundsW: Float, boundsH: Float) {
        _windows.update { list ->
            list.map { w ->
                if (w.id != id || w.isMaximized) w else {
                    val nw = (w.width + dw).coerceIn(320f, (boundsW - w.x).coerceAtLeast(320f))
                    val nh = (w.height + dh).coerceIn(220f, (boundsH - w.y).coerceAtLeast(220f))
                    w.copy(width = nw, height = nh)
                }
            }
        }
    }

    fun snapWindow(id: String, left: Boolean, boundsW: Float, boundsH: Float) {
        _windows.update { list ->
            list.map { w ->
                if (w.id != id) w else w.copy(
                    isMaximized = false,
                    x = if (left) 0f else boundsW / 2f,
                    y = 0f,
                    width = boundsW / 2f,
                    height = boundsH,
                    isFocused = true,
                    zIndex = ++zCounter
                )
            }.map { if (it.id == id) it else it.copy(isFocused = false) }
        }
    }

    fun setWorkspace(index: Int) {
        val safe = index.coerceIn(0, (settings.value.workspaceCount - 1).coerceAtLeast(0))
        updateSettings { it.copy(activeWorkspace = safe) }
    }

    fun addWorkspace() {
        updateSettings { it.copy(workspaceCount = (it.workspaceCount + 1).coerceAtMost(6)) }
    }

    fun moveWindowToWorkspace(id: String, workspace: Int) {
        _windows.update { list -> list.map { if (it.id == id) it.copy(workspace = workspace) else it } }
    }

    fun notify(title: String, message: String, isError: Boolean = false) {
        _notifications.update { listOf(DesktopNotification(UUID.randomUUID().toString(), title, message, isError = isError)) + it.take(30) }
    }

    fun dismissNotification(id: String) { _notifications.update { it.filterNot { n -> n.id == id } } }

    fun upsertTask(task: TaskRecord) {
        _tasks.update { list ->
            val idx = list.indexOfFirst { it.id == task.id }
            if (idx >= 0) list.toMutableList().also { it[idx] = task } else listOf(task) + list
        }
    }

    fun removeTask(id: String) { _tasks.update { it.filterNot { t -> t.id == id } } }

    fun startRuntimeInstall() {
        viewModelScope.launch {
            val taskId = "runtime-install"
            upsertTask(TaskRecord(taskId, "Installing Ubuntu runtime", "Checking environment...", 0.05f, true))
            val result = container.runtimeManager.installOrRepair(
                onProgress = { detail, progress ->
                    upsertTask(TaskRecord(taskId, "Installing Ubuntu runtime", detail, progress, true))
                }
            )
            val state = container.runtimeManager.detectRuntime()
            _runtimeState.value = state
            container.settingsStore.update { it.copy(runtimeInstalled = state.installed, runtimeRoot = state.rootfsPath) }
            if (result.isSuccess) {
                upsertTask(TaskRecord(taskId, "Ubuntu runtime ready", result.getOrNull() ?: "Installed", 1f, false))
                notify("Runtime ready", result.getOrNull() ?: "Ubuntu runtime installed.")
            } else {
                val err = result.exceptionOrNull()?.message ?: "Unknown error"
                upsertTask(TaskRecord(taskId, "Runtime install failed", err, null, false, err))
                notify("Runtime install failed", err, isError = true)
            }
        }
    }

    fun runHealthCheck() {
        viewModelScope.launch {
            val taskId = "runtime-health"
            upsertTask(TaskRecord(taskId, "Runtime health check", "Checking...", 0.2f, true))
            val result = container.runtimeManager.healthCheck()
            _runtimeState.value = container.runtimeManager.detectRuntime()
            if (result.isSuccess) {
                upsertTask(TaskRecord(taskId, "Runtime healthy", result.getOrNull() ?: "OK", 1f, false))
                notify("Runtime health", result.getOrNull() ?: "OK")
            } else {
                val err = result.exceptionOrNull()?.message ?: "Health check failed"
                upsertTask(TaskRecord(taskId, "Runtime health issue", err, null, false, err))
                notify("Runtime health issue", err, isError = true)
            }
        }
    }
}

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return AppViewModel(container) as T
    }
}
