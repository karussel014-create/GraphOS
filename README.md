# GraphOS 0.12.0

GraphOS is a rootless Android app that provides a Linux-like desktop environment with an optional Ubuntu userspace (PRoot) runtime. It is **not** a custom ROM, not a kernel, and does not provide root/systemd/bootloader access.

## What is implemented (this build)
- Android native app (Kotlin + Jetpack Compose, Material 3) with desktop shell: top panel, dock, launcher, workspace switcher, notifications/quick settings.
- In-app window manager: open/focus/minimize/maximize/close, drag, resize handle, snap left/right, workspace assignment.
- Built-in apps: Settings, Terminal (real process-backed shell session with command history), Files (app-private storage + SAF import/export), Editor (SAF open/save), Browser (WebView), Calculator (safe parser), Monitor, Disks, Software (apt frontend via runtime), Runtime Manager, Images (SAF), Media (SAF + MediaPlayer), Archives (safe tar/tar.gz/tar.xz/zip extract + create), Notes (local notes), Clock (time + stopwatch), Text Viewer (SAF read-only viewer), About (system info and copyable diagnostics).
- Runtime manager: detects rootfs/proot, manifest/local-rootfs import flow, checksum verification (when configured), extraction (tar/tar.gz/tar.xz), health check, command execution via PRoot.
- Persistence: DataStore settings (theme/accent/wallpaper/workspaces/pinned apps/onboarding/runtime flags).
- Appearance: light/dark themes, accent presets + custom hex, wallpapers, theme presets, and icon theme selection.
- Icons: 18 curated Yaru 48x48 PNG app icons bundled from Ubuntu Yaru (`app/src/main/assets/icons/yaru/`, CC BY-SA 4.0 / GPL-3.0, see `ATTRIBUTION.md` and `COPYING`) with cached asset loading and a Material vector fallback for the "GraphOS" icon theme.
- Original GraphOS vector launcher icon.

## Honest limitations
- **No Ubuntu rootfs bundled** (keeps APK small). You must provide a verified arm64 rootfs tarball.
- **PRoot is bundled for arm64-v8a** (`libproot.so`, `libproot-loader.so`, `libtalloc.so` built from `termux/proot` source); it is extracted by Android to `nativeLibraryDir` so it can execute on Android 10+ without an external loader path. A custom `proot` can still be imported into `files/runtime/bin/proot`.
- Terminal is process-backed but not a full PTY/ANSI terminal emulator yet (line-stream fallback). Interactive ncurses apps may be limited.
- No real systemd init, no root, limited mounts/devices, PRoot performance overhead.
- Package operations require installed runtime + network + working apt repos inside rootfs.
- Archive extraction rejects path traversal, unsafe links and absolute symlinks; existing destination files are never silently overwritten.
- **Adding XFCE inside the Ubuntu runtime is experimental**. It can be attempted via PRoot (e.g. `apt` + `xfce4` + a VNC/X server session), but there is no systemd, no hardware-accelerated desktop stack, and performance/compatibility may be limited on Android.
- Not built/tested on-device in this environment? See build status below.

## Project structure
- `app/` Android app (Compose UI, apps, runtime/storage/data)
- `core-rust/` real Rust core (path/archive safety, manifest parsing, streaming SHA-256, C ABI + JNI), compiled to `app/src/main/jniLibs/arm64-v8a/libgraphos_core.so`; rebuild with `./scripts/build-core.sh`
- `runtime/` runtime notes/manifests
- `docs/` build/runtime/limitations/status
- `scripts/` helper scripts

## Build (Termux / local)
Prereqs (installed in this environment): Java 21, Gradle 9.6.0, Android SDK (platform 34, build-tools 34.0.0), Kotlin 2.4.x tool. Rust with `aarch64-linux-android` std (Termux) for rebuilding `core-rust`; prebuilt `libgraphos_core.so` is included. NDK not required.

Recommended (local Gradle, no wrapper jar download):
```bash
cd /data/data/com.termux/files/home/GraphOS
JAVA_HOME=$PREFIX/lib/jvm/java-21-openjdk ANDROID_HOME=$HOME/android-sdk gradle :app:assembleDebug
```

APK output (if build succeeds):
`app/build/outputs/apk/debug/app-debug.apk`

## Runtime setup (manual/local import)
1. Open GraphOS > Runtime Manager.
2. Provide a trusted Ubuntu arm64 rootfs tarball (e.g. `ubuntu-rootfs.tar.gz`) and set SHA-256 in `files/runtime/manifest.properties` (or place archive in `files/runtime/`).
3. PRoot is included automatically; optionally override it with a compatible arm64 `proot` binary at `files/runtime/bin/proot`.
4. Tap Install/Import, then Health check.
5. Open Terminal (uses runtime when installed).

## Safety
- No root required. No system partition changes.
- Path and symlink/hardlink safety checks for archive extraction enforced by the Rust core (Kotlin fallback if native lib is absent).
- Streaming SHA-256 verification via the Rust core.
- SAF used for user-selected documents. No telemetry.

## License
No license file added by default (spec said "choose a suitable project license only if requested"). Add one before distribution.
