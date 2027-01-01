# GraphOS 0.11 Scope (completed baseline)

Version: `0.11.0` (`versionCode = 11`, display "0.11")

## Delivered in 0.11
- Real Archive Manager (SAF extract/create, Rust core path/link validation).
- Rust core 0.11.0 (path/archive safety, manifest parsing, SHA-256, C ABI + JNI).
- Runtime hardening + bundled arm64 PRoot (`libproot.so`/loader/talloc).
- New apps: Notes, Clock, Text Viewer, About, Units, Text Tools; terminal history/restart.

## Carried into 0.12.0
- Desktop shell/window manager, all 0.11 apps, bundled PRoot, rootless Ubuntu runtime via user-supplied rootfs.
- 0.12.0 focuses on Ubuntu desktop polish, Yaru icons, theme engine, system-app/runtime upgrades. No GraphOS Paint (0.13.0).
