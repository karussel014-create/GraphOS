package com.graphos.app.ui.icons

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.ui.graphics.vector.ImageVector
import com.graphos.app.data.AppKind

/**
 * Provides Material vector fallback icons by GraphOS app id.
 * When iconTheme is "yaru", AppIcon / YaruIconProvider render the curated
 * Yaru PNG assets from assets/icons/yaru/48x48 first and use this resolver
 * only when an asset is missing.
 */
object IconResolver {
    fun appIcon(app: AppKind, iconTheme: String = "yaru"): ImageVector {
        return when (app) {
            AppKind.LAUNCHER -> Icons.AutoMirrored.Filled.List
            AppKind.TERMINAL -> Icons.Default.Terminal
            AppKind.FILES -> Icons.Default.Folder
            AppKind.SETTINGS -> Icons.Default.Settings
            AppKind.EDITOR -> Icons.Default.Edit
            AppKind.BROWSER -> Icons.Default.Public
            AppKind.CALCULATOR -> Icons.Default.Calculate
            AppKind.MONITOR -> Icons.Default.Info
            AppKind.SOFTWARE -> Icons.Default.Apps
            AppKind.RUNTIME -> Icons.Default.Build
            AppKind.DISKS -> Icons.Default.Storage
            AppKind.IMAGES -> Icons.Default.Image
            AppKind.MEDIA -> Icons.Default.PlayArrow
            AppKind.ARCHIVES -> Icons.Default.Archive
            AppKind.NOTES -> Icons.AutoMirrored.Filled.Notes
            AppKind.CLOCK -> Icons.Default.LockClock
            AppKind.TEXTVIEWER -> Icons.Default.Description
            AppKind.ABOUT -> Icons.AutoMirrored.Filled.Help
            AppKind.UNITS -> Icons.Default.SwapHoriz
            AppKind.TEXTTOOLS -> Icons.Default.TextFields
        }
    }

    fun iconNameFor(app: AppKind): String = when (app) {
        AppKind.LAUNCHER -> "view-app-grid"
        AppKind.TERMINAL -> "utilities-terminal"
        AppKind.FILES -> "system-file-manager"
        AppKind.SETTINGS -> "preferences-system"
        AppKind.EDITOR -> "accessories-text-editor"
        AppKind.BROWSER -> "web-browser"
        AppKind.CALCULATOR -> "accessories-calculator"
        AppKind.MONITOR -> "utilities-system-monitor"
        AppKind.SOFTWARE -> "software-store"
        AppKind.RUNTIME -> "system-software-install"
        AppKind.DISKS -> "drive-harddisk"
        AppKind.IMAGES -> "image-x-generic"
        AppKind.MEDIA -> "multimedia-video-player"
        AppKind.ARCHIVES -> "package-x-generic"
        AppKind.NOTES -> "note"
        AppKind.CLOCK -> "clock"
        AppKind.TEXTVIEWER -> "text-x-generic"
        AppKind.ABOUT -> "help-about"
        AppKind.UNITS -> "accessories-calculator"
        AppKind.TEXTTOOLS -> "accessories-text-editor"
    }
}
