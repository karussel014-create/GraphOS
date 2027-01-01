package com.graphos.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "graphos_settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val darkTheme = booleanPreferencesKey("dark_theme")
        val accent = stringPreferencesKey("accent")
        val customAccentHex = stringPreferencesKey("custom_accent_hex")
        val themeName = stringPreferencesKey("theme_name")
        val iconTheme = stringPreferencesKey("icon_theme")
        val wallpaper = stringPreferencesKey("wallpaper")
        val dockAutoHide = booleanPreferencesKey("dock_auto_hide")
        val reducedMotion = booleanPreferencesKey("reduced_motion")
        val fontScale = floatPreferencesKey("font_scale")
        val showDesktopIcons = booleanPreferencesKey("show_desktop_icons")
        val terminalFontSize = intPreferencesKey("terminal_font_size")
        val terminalShell = stringPreferencesKey("terminal_shell")
        val onboardingComplete = booleanPreferencesKey("onboarding_complete")
        val runtimeInstalled = booleanPreferencesKey("runtime_installed")
        val runtimeRoot = stringPreferencesKey("runtime_root")
        val pinnedApps = stringPreferencesKey("pinned_apps")
        val recentApps = stringPreferencesKey("recent_apps")
        val favoriteApps = stringPreferencesKey("favorite_apps")
        val workspaceCount = intPreferencesKey("workspace_count")
        val activeWorkspace = intPreferencesKey("active_workspace")
        val desktopModeOnly = booleanPreferencesKey("desktop_mode_only")
    }

    val flow: Flow<GraphOSSettings> = context.dataStore.data.map { p ->
        GraphOSSettings(
            darkTheme = p[Keys.darkTheme] ?: true,
            accentColor = AccentColor.fromKey(p[Keys.accent] ?: AccentColor.TEAL.key),
            customAccentHex = p[Keys.customAccentHex] ?: "#2D7D6F",
            themeName = p[Keys.themeName] ?: "graphos-default",
            iconTheme = p[Keys.iconTheme] ?: "yaru",
            wallpaperId = p[Keys.wallpaper] ?: "graphite",
            dockAutoHide = p[Keys.dockAutoHide] ?: false,
            reducedMotion = p[Keys.reducedMotion] ?: false,
            fontScale = p[Keys.fontScale] ?: 1.0f,
            showDesktopIcons = p[Keys.showDesktopIcons] ?: true,
            terminalFontSize = p[Keys.terminalFontSize] ?: 14,
            terminalShell = p[Keys.terminalShell] ?: "auto",
            onboardingComplete = p[Keys.onboardingComplete] ?: false,
            runtimeInstalled = p[Keys.runtimeInstalled] ?: false,
            runtimeRoot = p[Keys.runtimeRoot] ?: "",
            pinnedApps = (p[Keys.pinnedApps] ?: "launcher,terminal,files,browser,settings")
                .split(",").filter { it.isNotBlank() },
            recentApps = (p[Keys.recentApps] ?: "")
                .split(",").filter { it.isNotBlank() },
            favoriteApps = (p[Keys.favoriteApps] ?: "terminal,files,browser")
                .split(",").filter { it.isNotBlank() },
            workspaceCount = p[Keys.workspaceCount] ?: 2,
            activeWorkspace = p[Keys.activeWorkspace] ?: 0,
            desktopModeOnly = p[Keys.desktopModeOnly] ?: false
        )
    }

    suspend fun update(transform: (GraphOSSettings) -> GraphOSSettings) {
        context.dataStore.edit { p ->
            val current = GraphOSSettings(
                darkTheme = p[Keys.darkTheme] ?: true,
                accentColor = AccentColor.fromKey(p[Keys.accent] ?: AccentColor.TEAL.key),
                customAccentHex = p[Keys.customAccentHex] ?: "#2D7D6F",
                themeName = p[Keys.themeName] ?: "graphos-default",
                iconTheme = p[Keys.iconTheme] ?: "yaru",
                wallpaperId = p[Keys.wallpaper] ?: "graphite",
                dockAutoHide = p[Keys.dockAutoHide] ?: false,
                reducedMotion = p[Keys.reducedMotion] ?: false,
                fontScale = p[Keys.fontScale] ?: 1.0f,
                showDesktopIcons = p[Keys.showDesktopIcons] ?: true,
                terminalFontSize = p[Keys.terminalFontSize] ?: 14,
                terminalShell = p[Keys.terminalShell] ?: "auto",
                onboardingComplete = p[Keys.onboardingComplete] ?: false,
                runtimeInstalled = p[Keys.runtimeInstalled] ?: false,
                runtimeRoot = p[Keys.runtimeRoot] ?: "",
                pinnedApps = (p[Keys.pinnedApps] ?: "launcher,terminal,files,browser,settings")
                    .split(",").filter { it.isNotBlank() },
                recentApps = (p[Keys.recentApps] ?: "")
                    .split(",").filter { it.isNotBlank() },
                favoriteApps = (p[Keys.favoriteApps] ?: "terminal,files,browser")
                    .split(",").filter { it.isNotBlank() },
                workspaceCount = p[Keys.workspaceCount] ?: 2,
                activeWorkspace = p[Keys.activeWorkspace] ?: 0,
                desktopModeOnly = p[Keys.desktopModeOnly] ?: false
            )
            val s = transform(current)
            p[Keys.darkTheme] = s.darkTheme
            p[Keys.accent] = s.accentColor.key
            p[Keys.customAccentHex] = s.customAccentHex
            p[Keys.themeName] = s.themeName
            p[Keys.iconTheme] = s.iconTheme
            p[Keys.wallpaper] = s.wallpaperId
            p[Keys.dockAutoHide] = s.dockAutoHide
            p[Keys.reducedMotion] = s.reducedMotion
            p[Keys.fontScale] = s.fontScale
            p[Keys.showDesktopIcons] = s.showDesktopIcons
            p[Keys.terminalFontSize] = s.terminalFontSize
            p[Keys.terminalShell] = s.terminalShell
            p[Keys.onboardingComplete] = s.onboardingComplete
            p[Keys.runtimeInstalled] = s.runtimeInstalled
            p[Keys.runtimeRoot] = s.runtimeRoot
            p[Keys.pinnedApps] = s.pinnedApps.joinToString(",")
            p[Keys.workspaceCount] = s.workspaceCount
            p[Keys.activeWorkspace] = s.activeWorkspace
            p[Keys.desktopModeOnly] = s.desktopModeOnly
        }
    }
}
