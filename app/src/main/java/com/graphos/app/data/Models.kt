package com.graphos.app.data

import androidx.compose.ui.graphics.Color

enum class AccentColor(val key: String, val label: String, val color: Long) {
    TEAL("teal", "Teal", 0xFF2D7D6F),
    BLUE("blue", "Blue", 0xFF3A6EA5),
    ORANGE("orange", "Ubuntu Orange", 0xFFE95420),
    PLUM("plum", "Aubergine", 0xFF772953),
    GREEN("green", "Green", 0xFF4E8A5B),
    CUSTOM("custom", "Custom", 0xFF2D7D6F);

    fun toColor(): Color = Color(color)

    companion object {
        fun fromKey(key: String): AccentColor = entries.find { it.key == key } ?: TEAL
    }
}

data class GraphOSSettings(
    val darkTheme: Boolean = true,
    val accentColor: AccentColor = AccentColor.TEAL,
    val customAccentHex: String = "#2D7D6F",
    val themeName: String = "graphos-default",
    val iconTheme: String = "yaru",
    val wallpaperId: String = "graphite",
    val dockAutoHide: Boolean = false,
    val reducedMotion: Boolean = false,
    val fontScale: Float = 1.0f,
    val showDesktopIcons: Boolean = true,
    val terminalFontSize: Int = 14,
    val terminalShell: String = "auto",
    val onboardingComplete: Boolean = false,
    val runtimeInstalled: Boolean = false,
    val runtimeRoot: String = "",
    val pinnedApps: List<String> = listOf("launcher", "terminal", "files", "browser", "settings"),
    val recentApps: List<String> = emptyList(),
    val favoriteApps: List<String> = listOf("terminal", "files", "browser"),
    val workspaceCount: Int = 2,
    val activeWorkspace: Int = 0,
    val desktopModeOnly: Boolean = false
)

data class RuntimeState(
    val installed: Boolean = false,
    val rootfsPath: String = "",
    val prootPath: String = "",
    val ubuntuVersion: String = "",
    val lastHealthCheck: Long = 0L,
    val lastError: String? = null
)

enum class AppKind(val id: String, val label: String, val description: String, val category: String) {
    LAUNCHER("launcher", "Launcher", "Search and open apps", "System"),
    TERMINAL("terminal", "Terminal", "Run shell commands", "System"),
    FILES("files", "Files", "Manage files and storage", "System"),
    SETTINGS("settings", "Settings", "Configure GraphOS", "System"),
    EDITOR("editor", "Editor", "Edit text and code", "Utilities"),
    BROWSER("browser", "Browser", "Browse the web", "Internet"),
    SOFTWARE("software", "Software", "Manage packages", "System"),
    MONITOR("monitor", "Monitor", "View runtime and app status", "System"),
    DISKS("disks", "Disks", "Storage and cleanup", "System"),
    CALCULATOR("calculator", "Calculator", "Quick calculations", "Utilities"),
    ARCHIVES("archives", "Archives", "Extract and create archives", "Utilities"),
    IMAGES("images", "Images", "View images", "Media"),
    MEDIA("media", "Media", "Play audio and video", "Media"),
    RUNTIME("runtime", "Runtime Manager", "Install and repair Ubuntu runtime", "System"),
    NOTES("notes", "Notes", "Quick notes saved locally", "Utilities"),
    CLOCK("clock", "Clock", "Time, stopwatch and timer", "Utilities"),
    TEXTVIEWER("textviewer", "Text Viewer", "Open and read text files", "Utilities"),
    ABOUT("about", "About", "System info and diagnostics", "System"),
    UNITS("units", "Units", "Convert units and measurements", "Utilities"),
    TEXTTOOLS("texttools", "Text Tools", "Hashes, Base64, URL encoding and text transforms", "Utilities");

    companion object {
        fun fromId(id: String): AppKind? = entries.find { it.id == id }
        val launchable = entries.filter { it != LAUNCHER }
    }
}

data class WindowState(
    val id: String,
    val app: AppKind,
    val title: String,
    val workspace: Int = 0,
    val x: Float = 40f,
    val y: Float = 80f,
    val width: Float = 900f,
    val height: Float = 620f,
    val zIndex: Int = 0,
    val isMinimized: Boolean = false,
    val isMaximized: Boolean = false,
    val isFocused: Boolean = false,
    val restoreX: Float = 40f,
    val restoreY: Float = 80f,
    val restoreWidth: Float = 900f,
    val restoreHeight: Float = 620f
)

data class DesktopNotification(
    val id: String,
    val title: String,
    val message: String,
    val timeMs: Long = System.currentTimeMillis(),
    val isError: Boolean = false
)

data class TaskRecord(
    val id: String,
    val title: String,
    val detail: String,
    val progress: Float? = null,
    val running: Boolean = false,
    val error: String? = null
)
