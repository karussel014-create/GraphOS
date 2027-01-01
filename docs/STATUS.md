# GraphOS 0.12.0 - Status

## Implemented (0.12.0)
- Version bumped to 0.12.0 (`versionCode 12`). GraphOS Paint / any drawing editor features excluded (reserved for 0.13.0).
- Theme/appearance foundation: dark/light theme, accent presets + custom accent hex, wallpaper presets (graphite/ocean/sunset/forest/aubergine/ubuntu), icon-theme selection setting, theme preset buttons (GraphOS Default / Ubuntu Yaru).
- Icon integration foundation: `ui/icons/IconResolver.kt` + app icon name mappings (`assets/icons/mappings/app-icons.json`) + Yaru attribution scaffold (`assets/icons/yaru/ATTRIBUTION.md`). Material icon fallback remains active (curated Yaru SVG/PNG pack not fully bundled).
- Desktop/launcher: launcher now includes search, categories, favorites/recents sections, and session/runtime shortcuts; desktop/dock icons wired through icon resolver.
- Terminal: real process-backed multi-tab shell sessions (new/close/restart/stop/clear/history/sysinfo) with Ubuntu-via-PRoot or Android fallback.
- Browser: real WebView with tabs, address bar, back/forward/reload, progress/title, bookmarks, and download start via DownloadManager.
- Files: app-private storage browser with SAF import/export, search, create folder, rename, copy (files), move, info, delete.
- Runtime (preserved/hardened): local/manifest rootfs import, SHA-256 verification when configured, safe tar extraction with core validation, bundled arm64 PRoot (`libproot.so`/loader/talloc), health check, command execution via PRoot. Added trusted runtime manifest template (`assets/runtime-manifest.template.properties`); no URL/SHA invented.

## Partial / Simplified
- Yaru icon pack: naming/mapping/resolver scaffold present, but curated Yaru SVG/PNG assets are not fully vendored in this build.
- Terminal is process-backed (not full PTY/ANSI emulator). ncurses/full-screen apps limited.
- File manager supports app-private storage + SAF import/export; full device/SD/USB volume browser depends on Android grants/providers.
- Browser is WebView-based; bookmarks/history/downloads are basic (not full Chrome/Firefox parity).
- Ubuntu rootfs is not bundled (user supplies trusted archive/URL+SHA).

## Not included
- GraphOS Paint / Ibis Paint-inspired editor/canvas/brush/layers (0.13.0 only).
- Bundled Ubuntu rootfs.
- Full XFCE/graphical Linux desktop session.
- Full native PTY terminal emulator.

## Build / Test
- Build-tested: assembleDebug rerun after 0.12 changes (see latest build command/result).
- Device-tested: not yet tested.
