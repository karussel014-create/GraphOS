# Yaru icons in GraphOS

This folder contains curated 48x48 PNG icons taken from the upstream Ubuntu Yaru
icon theme (`icons/Yaru/48x48/{apps,devices,mimetypes}`), resolved through its
freedesktop-compatible symlink names.

- Upstream project: https://github.com/ubuntu/yaru
- Artwork attribution: **Yaru Icons** (Canonical/Ubuntu Yaru contributors)
- License: Creative Commons Attribution-ShareAlike 4.0 International (CC BY-SA 4.0)
  or GNU GPL v3, as stated in upstream `icons/COPYING` (bundled here as `COPYING`).
- Symlink aliases originally used (e.g. `utilities-terminal`, `system-file-manager`,
  `web-browser`) are mapped to their resolved PNG filenames in
  `../mappings/app-icons.json`.

Icons are loaded by `ui/icons/YaruIconProvider.kt` and rendered by `ui/icons/AppIcon.kt`.
Selecting the "GraphOS" icon theme in Settings uses the Material vector fallback
from `ui/icons/IconResolver.kt` instead.
