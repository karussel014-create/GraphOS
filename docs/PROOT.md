# PRoot compatibility notes (important)

GraphOS bundles a GraphOS-compatible arm64 PRoot in
`app/src/main/jniLibs/arm64-v8a/` (`libproot.so`, `libproot-loader.so`, `libtalloc.so`),
built from `termux/proot` source (proot 5.1.107.80) with `HAS_LOADER_32BIT` disabled,
`PROOT_UNBUNDLE_LOADER` unset (honors `PROOT_LOADER`), and `libtalloc.so.2` renamed to
`libtalloc.so` in `DT_NEEDED` so Android extracts all three as native libraries.
Android extracts them to `nativeLibraryDir` (`apk_data_file` label, executable), which
avoids the `app_data_file` exec restriction on Android 10+. You may still override
PRoot by importing an arm64 binary into `files/runtime/bin/proot`
(**Runtime Manager → Pick PRoot binary**); `RuntimeManager` prefers the bundled
`nativeLibraryDir/libproot.so`.

## Why Termux's proot binary usually fails inside GraphOS
Termux's `proot` package is patched for Termux's own private paths. Inspecting
`/data/data/com.termux/files/usr/bin/proot` shows hardcoded strings:
- loader: `/data/data/com.termux/files/applib/libproot-loader.so`
- temp dir: `/data/data/com.termux/files/usr/tmp/`
- RUNPATH: `/data/data/com.termux/files/usr/lib`
- `DT_NEEDED`: `libtalloc.so.2`, `libandroid-shmem.so`, `libc.so`

`/data/data/com.termux` is mode `0700`, so GraphOS (a different Android UID)
cannot read any of those paths. Termux's proot also does not honor the
`PROOT_LOADER` environment variable.

A PRoot binary that works in GraphOS must:
- be arm64-v8a and use `/system/bin/linker64` (Android bionic)
- locate its loader relative to its own directory or via an environment variable
  that can point into `files/runtime/bin/` (or be bundled in `nativeLibraryDir`)
- use a writable temp directory configurable via `PROOT_TMP_DIR`
- depend only on `libc.so` + libraries imported alongside it into
  `files/runtime/bin/` (GraphOS sets `LD_LIBRARY_PATH` to that directory)

## Verified runtime environment (Android 15, targetSdk 34)
`RuntimeManager` sets `PROOT_TMP_DIR` to `files/runtime/tmp`, removes `LD_PRELOAD`
(Termux's `termux-exec` preload breaks `execve` inside PRoot), and sets
`LD_LIBRARY_PATH` to `files/runtime/bin:<nativeLibraryDir>`. `PROOT_LOADER` is
only set when a real loader file exists (`nativeLibraryDir/libproot-loader.so`,
`files/runtime/bin/libproot-loader.so`, or `files/runtime/bin/loader`); the
stock Termux binary ignores `PROOT_LOADER` because that string is absent from it.

SELinux note: on Android 10+ with `targetSdk >= 29`, executing binaries from
`app_data_file` (`files/runtime/bin/proot` / loader) can fail with
`Permission denied`, while binaries extracted from the APK into
`nativeLibraryDir` (`apk_data_file`) are executable. Patching a stock Termux
proot's hardcoded loader path to an `app_data_file` path was tested and still
failed with `execve(...): Permission denied`. The reliable path is building
`proot` + `libproot-loader.so` from `termux/proot` source and bundling them as
`app/src/main/jniLibs/arm64-v8a/libproot.so` and `libproot-loader.so`; upstream
source honors `PROOT_LOADER`. `RuntimeManager.resolveProot()` prefers
`nativeLibraryDir/libproot.so` when present.

## Files to import via Runtime Manager
For the user-provided Termux assets in `/sdcard/Download`:
- `ubuntu-base-24.04.3-base-arm64.tar.gz` → **Pick rootfs tarball**
  (SHA-256 `7b2dced6dd56ad5e4a813fa25c8de307b655fdabc6ea9213175a92c48dabb048`;
  put it in `files/runtime/` or set `rootfs.sha256` in `manifest.properties`)
- `proot-termux-arm64` → **Pick PRoot binary** (only works if its hardcoded
  Termux paths are patched to GraphOS-accessible paths, or if you supply a
  differently built PRoot)
- `libtalloc.so.2`, `libandroid-shmem.so` → **Pick runtime library (.so)**
- `libproot-loader.so` → required by Termux's PRoot if patched accordingly

## Checking what a proot binary needs
```bash
readelf -l proot | grep -A2 INTERP
readelf -d proot | grep -E 'NEEDED|RUNPATH'
strings proot | grep -E 'proot-loader|/tmp|PROOT_'
```

## Health check
After importing rootfs + PRoot + libraries, tap **Install / Import** then
**Health check** in Runtime Manager. If it fails, the error text is saved to
`files/runtime/state.properties` under `last.error` and shown in the app.
