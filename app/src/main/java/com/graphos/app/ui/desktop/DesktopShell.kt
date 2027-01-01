package com.graphos.app.ui.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Minimize
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.graphos.app.data.AppKind
import com.graphos.app.data.WindowState
import com.graphos.app.ui.AppViewModel
import com.graphos.app.ui.apps.AppWindowContent
import com.graphos.app.ui.launcher.LauncherSheet
import com.graphos.app.ui.theme.graphOSPalette
import com.graphos.app.ui.theme.resolveAccent
import com.graphos.app.ui.icons.AppIcon
import com.graphos.app.ui.icons.IconResolver
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun DesktopShell(vm: AppViewModel) {
    val settings by vm.settings.collectAsState()
    val windows by vm.windows.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val launcherOpen by vm.launcherOpen.collectAsState()
    val runtime by vm.runtimeState.collectAsState()
    var showNotifications by remember { mutableStateOf(false) }
    var showQuickSettings by remember { mutableStateOf(false) }

    val accent = resolveAccent(settings.accentColor, settings.customAccentHex)
    val palette = graphOSPalette(settings.darkTheme, accent, settings.wallpaperId)
    val wallpaperBrush = Brush.linearGradient(listOf(palette.desktopTop, palette.desktopBottom))

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(wallpaperBrush)) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val topBarH = 44.dp
        val dockH = 72.dp
        val topPx = with(density) { topBarH.toPx() }
        val dockPx = with(density) { dockH.toPx() }
        val usableH = (maxH - topPx - dockPx).coerceAtLeast(300f)

        val workspaceWindows = windows.filter { it.workspace == settings.activeWorkspace }

        // Desktop area
        Box(modifier = Modifier.fillMaxSize().padding(top = topBarH, bottom = dockH)) {
            // Desktop icons
            if (settings.showDesktopIcons) {
                Column(
                    modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(AppKind.FILES, AppKind.TERMINAL, AppKind.BROWSER, AppKind.SETTINGS, AppKind.RUNTIME).forEach { app ->
                        DesktopIcon(app = app, iconTheme = settings.iconTheme, onClick = { vm.openApp(app) })
                    }
                }
            }

            // Windows
            workspaceWindows.sortedBy { it.zIndex }.forEach { win ->
                if (!win.isMinimized) {
                    DesktopWindow(
                        win = win,
                        boundsW = maxW,
                        boundsH = usableH,
                        onFocus = { vm.focusWindow(win.id) },
                        onClose = { vm.closeWindow(win.id) },
                        onMinimize = { vm.minimizeWindow(win.id) },
                        onMaximize = { vm.toggleMaximize(win.id, maxW, usableH) },
                        onMove = { dx, dy -> vm.moveWindow(win.id, dx, dy, maxW, usableH) },
                        onResize = { dw, dh -> vm.resizeWindow(win.id, dw, dh, maxW, usableH) },
                        onSnapLeft = { vm.snapWindow(win.id, true, maxW, usableH) },
                        onSnapRight = { vm.snapWindow(win.id, false, maxW, usableH) },
                        iconTheme = settings.iconTheme
                    ) {
                        AppWindowContent(app = win.app, vm = vm, windowId = win.id)
                    }
                }
            }
        }

        // Top panel
        TopPanel(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(topBarH),
            workspace = settings.activeWorkspace,
            workspaceCount = settings.workspaceCount,
            activeTitle = workspaceWindows.filter { !it.isMinimized }.maxByOrNull { it.zIndex }?.title ?: "Desktop",
            notificationCount = notifications.size,
            onLauncher = { vm.toggleLauncher() },
            onWorkspace = { vm.setWorkspace((settings.activeWorkspace + 1) % settings.workspaceCount.coerceAtLeast(1)) },
            onNotifications = { showNotifications = !showNotifications; showQuickSettings = false },
            onQuickSettings = { showQuickSettings = !showQuickSettings; showNotifications = false }
        )

        // Dock
        Dock(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dockH),
            pinned = settings.pinnedApps,
            running = workspaceWindows.map { it.app.id }.toSet(),
            iconTheme = settings.iconTheme,
            onAppClick = { id ->
                val kind = AppKind.fromId(id)
                if (kind == AppKind.LAUNCHER) vm.toggleLauncher() else if (kind != null) vm.openApp(kind)
            }
        )

        // Notifications panel
        if (showNotifications) {
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = topBarH + 8.dp, end = 8.dp).width(320.dp),
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 4.dp,
                shadowElevation = 8.dp
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text("Notifications", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    if (notifications.isEmpty()) {
                        Text("No notifications", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        notifications.take(8).forEach { n ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clickable { vm.dismissNotification(n.id) }) {
                                Text(n.title, fontWeight = FontWeight.Medium, color = if (n.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                                Text(n.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // Quick settings
        if (showQuickSettings) {
            Surface(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = topBarH + 8.dp, end = 8.dp).width(300.dp),
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 4.dp,
                shadowElevation = 8.dp
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Quick settings", style = MaterialTheme.typography.titleMedium)
                    Text("Runtime: ${if (runtime.installed) "Installed" else "Not installed"}", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickAction("Theme") { vm.updateSettings { it.copy(darkTheme = !it.darkTheme) } }
                        QuickAction("Settings") { vm.openApp(AppKind.SETTINGS); showQuickSettings = false }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickAction("Terminal") { vm.openApp(AppKind.TERMINAL); showQuickSettings = false }
                        QuickAction("Runtime") { vm.openApp(AppKind.RUNTIME); showQuickSettings = false }
                    }
                    Text("Workspace ${settings.activeWorkspace + 1}/${settings.workspaceCount}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Launcher overlay
        if (launcherOpen) {
            LauncherSheet(vm = vm, onDismiss = { vm.closeLauncher() })
        }
    }
}

@Composable
private fun TopPanel(
    modifier: Modifier,
    workspace: Int,
    workspaceCount: Int,
    activeTitle: String,
    notificationCount: Int,
    onLauncher: () -> Unit,
    onWorkspace: () -> Unit,
    onNotifications: () -> Unit,
    onQuickSettings: () -> Unit
) {
    val time = remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            time.value = SimpleDateFormat("EEE d MMM  HH:mm", Locale.getDefault()).format(Date())
            delay(1000)
        }
    }
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f), tonalElevation = 2.dp) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onLauncher) { Icon(Icons.Default.Apps, contentDescription = "Launcher") }
            Surface(
                onClick = onWorkspace,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ) {
                Text("WS ${workspace + 1}/$workspaceCount", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.width(10.dp))
            Text(activeTitle, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(time.value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(onClick = onNotifications) {
                if (notificationCount > 0) {
                    BadgedBox(badge = { Badge { Text(notificationCount.coerceAtMost(9).toString()) } }) {
                        Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                    }
                } else {
                    Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                }
            }
            IconButton(onClick = onQuickSettings) { Icon(Icons.Default.Settings, contentDescription = "Quick settings") }
        }
    }
}

@Composable
private fun Dock(
    modifier: Modifier,
    pinned: List<String>,
    running: Set<String>,
    iconTheme: String,
    onAppClick: (String) -> Unit
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            tonalElevation = 3.dp,
            shadowElevation = 8.dp
        ) {
            Row(
                Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                pinned.forEach { id ->
                    val app = AppKind.fromId(id) ?: return@forEach
                    DockItem(app = app, running = running.contains(id), iconTheme = iconTheme, onClick = { onAppClick(id) })
                }
            }
        }
    }
}

@Composable
private fun DockItem(app: AppKind, running: Boolean, iconTheme: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(56.dp).clickable(onClick = onClick).padding(vertical = 4.dp)) {
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(42.dp)) {
            Box(contentAlignment = Alignment.Center) {
                AppIcon(app, iconTheme, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.size(4.dp).background(if (running) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape))
    }
}

@Composable
private fun DesktopIcon(app: AppKind, iconTheme: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.width(76.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), modifier = Modifier.size(48.dp)) {
            Box(contentAlignment = Alignment.Center) {
                AppIcon(app, iconTheme, modifier = Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(app.label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickAction(label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(label, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun appIcon(app: AppKind, iconTheme: String = "yaru"): androidx.compose.ui.graphics.vector.ImageVector = IconResolver.appIcon(app, iconTheme)
