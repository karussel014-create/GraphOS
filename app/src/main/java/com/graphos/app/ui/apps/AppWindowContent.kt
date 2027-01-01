package com.graphos.app.ui.apps

import androidx.compose.runtime.Composable
import com.graphos.app.data.AppKind
import com.graphos.app.ui.AppViewModel
import com.graphos.app.apps.calculator.CalculatorApp
import com.graphos.app.apps.editor.EditorApp
import com.graphos.app.apps.files.FilesApp
import com.graphos.app.apps.monitor.MonitorApp
import com.graphos.app.apps.settings.SettingsApp
import com.graphos.app.apps.terminal.TerminalApp
import com.graphos.app.apps.browser.BrowserApp
import com.graphos.app.apps.software.SoftwareApp
import com.graphos.app.apps.disks.DisksApp
import com.graphos.app.apps.archives.ArchivesApp
import com.graphos.app.apps.images.ImagesApp
import com.graphos.app.apps.media.MediaApp
import com.graphos.app.apps.runtime.RuntimeApp
import com.graphos.app.apps.notes.NotesApp
import com.graphos.app.apps.clock.ClockApp
import com.graphos.app.apps.textviewer.TextViewerApp
import com.graphos.app.apps.about.AboutApp
import com.graphos.app.apps.units.UnitsApp
import com.graphos.app.apps.texttools.TextToolsApp

@Composable
fun AppWindowContent(app: AppKind, vm: AppViewModel, windowId: String) {
    when (app) {
        AppKind.TERMINAL -> TerminalApp(vm)
        AppKind.FILES -> FilesApp(vm)
        AppKind.SETTINGS -> SettingsApp(vm)
        AppKind.EDITOR -> EditorApp(vm)
        AppKind.BROWSER -> BrowserApp()
        AppKind.SOFTWARE -> SoftwareApp(vm)
        AppKind.MONITOR -> MonitorApp(vm)
        AppKind.DISKS -> DisksApp(vm)
        AppKind.CALCULATOR -> CalculatorApp()
        AppKind.ARCHIVES -> ArchivesApp(vm)
        AppKind.IMAGES -> ImagesApp(vm)
        AppKind.MEDIA -> MediaApp(vm)
        AppKind.RUNTIME -> RuntimeApp(vm)
        AppKind.NOTES -> NotesApp(vm)
        AppKind.CLOCK -> ClockApp()
        AppKind.TEXTVIEWER -> TextViewerApp()
        AppKind.ABOUT -> AboutApp(vm)
        AppKind.UNITS -> UnitsApp()
        AppKind.TEXTTOOLS -> TextToolsApp()
        AppKind.LAUNCHER -> {}
    }
}
