# Bundled PRoot for GraphOS (arm64-v8a)

GraphOS bundles a real PRoot userspace runner so the Ubuntu runtime works on stock Android
10–15+ (tested target: Android 15, targetSdk 34, SELinux domain `untrusted_app`) **without root**
and without requiring Termux's `proot` binary.

## Why Termux's stock `proot` cannot be used directly inside GraphOS

Empirical findings on this device (Android 15):

1. **Loader path is hardcoded.** Termux's `proot` binary hardcodes
   `/data/data/com.termux/files/applib/libproot-loader.so` and ignores `PROOT_LOADER`.
   Another app's private data dir (`/data/data/com.termux`, mode `0700`) is unreachable
   from GraphOS's UID.
2. **`app_data_file` cannot be `execve()`'d.** For apps in `u:r:untrusted_app` targeting API 29+,
   SELinux denies `execute` on `app_data_file` (files in `filesDir` / `PROOT_TMP_DIR`).
   Both PRoot's built-in loader extraction (`extract_loader()` -> `mkstemp` in `PROOT_TMP_DIR`)
   and importing a `proot` binary into `runtime/bin/proot` fail `execve` with `EACCES`.
   Termux itself works around this in shell commands via `libtermux-exec.so` (`LD_PRELOAD`),
   which GraphOS does not (and must not) load.
3. **What IS allowed in `untrusted_app`:**
   - `execve()` of `apk_data_file` binaries (native libraries extracted from APK into
     `nativeLibraryDir` when `android:extractNativeLibs="true"`).
   - File-backed `mmap(..., PROT_EXEC, MAP_PRIVATE)` and `mprotect(..., PROT_READ|PROT_EXEC)`
     on `app_data_file` files (verified with native test programs on rootfs `libc.so.6`).
   - Anonymous `mmap` + `mprotect(PROT_EXEC)`.

PRoot never calls kernel `execve()` on guest binaries — it intercepts every guest `execve`
and runs the **loader** instead; the loader maps the guest ELF (and `ld-linux-aarch64.so.1`)
into memory and jumps to it. Therefore only the loader (and `proot` itself) needs to live on
`apk_data_file` (`nativeLibraryDir`). Rootfs binaries in `filesDir/runtime/rootfs` map fine.

## What is built

Source in `src/` is upstream `termux/proot` tag `v5.1.107.80` (GPL-2.0+, see `COPYING`), with one
change in `src/arch.h`: `HAS_LOADER_32BIT` disabled (GraphOS is arm64-v8a only with a 64-bit
Ubuntu rootfs). `build-proot.sh` compiles with `PROOT_UNBUNDLE_LOADER` so `get_loader_path()`
honors the `PROOT_LOADER` environment variable (`src/execve/enter.c`).

`build-proot.sh` also renames dependencies so everything is a standard `*.so` name that Android
extracts from `lib/arm64-v8a/`:

| APK entry | Role | Runtime location |
|---|---|---|
| `lib/arm64-v8a/libproot.so` | PRoot PIE executable (`PT_INTERP=/system/bin/linker64`), `RUNPATH=$ORIGIN`, `DT_NEEDED=libtalloc.so` | `nativeLibraryDir/libproot.so` |
| `lib/arm64-v8a/libproot-loader.so` | Static freestanding loader (`ET_EXEC`, base `0x2000000000`, no libc deps) | `nativeLibraryDir/libproot-loader.so` |
| `lib/arm64-v8a/libtalloc.so` | Termux `libtalloc` (`SONAME=libtalloc.so`, depends only on `libc.so`) | `nativeLibraryDir/libtalloc.so` |

`RuntimeManager.configureProotEnv()` sets:
- `LD_PRELOAD` removed (prevents `termux-exec` interference),
- `PROOT_TMP_DIR` = `filesDir/runtime/tmp` (scratch space for PRoot internal files, never exec'd),
- `LD_LIBRARY_PATH` = `nativeLibraryDir:runtime/bin`,
- `PROOT_LOADER` = `nativeLibraryDir/libproot-loader.so`.

## Rebuilding

Inside Termux (uses Termux `clang`, `make`, Python and `libtalloc`, no NDK required):

```sh
bash native/proot/build-proot.sh
```

Then rebuild the APK with Gradle (`:app:assembleDebug`). `src/` in this directory is included
so the rebuild is fully offline.
