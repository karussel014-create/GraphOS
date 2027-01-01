# Native Core & PRoot

## Rust core (`core-rust/`)
GraphOS ships a real, dependency-free Rust core compiled to
`app/src/main/jniLibs/arm64-v8a/libgraphos_core.so` and loaded by
`com.graphos.app.core.NativeBridge` (with a pure-Kotlin fallback via `Core`).

Implemented in Rust:
- strict relative-path sanitization and root containment checks
- archive entry validation for directories, symlinks and hardlinks (rootfs-aware)
- KEY=VALUE runtime manifest parsing/lookup
- Debian package name, SHA-256 hex, and PRoot bind-spec validation
- streaming SHA-256 (FIPS 180-4) used to verify rootfs archives
- panic-safe C ABI and JNI exports

Rebuild on device (Termux):
```bash
./scripts/build-core.sh
```
Termux's Rust toolchain includes `aarch64-linux-android` std out of the box and
targets Android API 30 with classic REL relocations for minSdk 26 compatibility.
`.cargo/config.toml` disables packed RELR relocations for older Android devices.

## PRoot (not bundled)
This build does not bundle a PRoot binary or an Ubuntu rootfs.

To enable Ubuntu runtime:
- Provide a compatible **arm64-v8a** `proot` binary in app-private `files/runtime/bin/proot`.
- If it needs shared libraries (e.g. `libtalloc.so.2` for Termux-built PRoot),
  import them via Runtime Manager into `files/runtime/bin/`; `LD_LIBRARY_PATH`
  includes that directory automatically.
- Provide a verified Ubuntu arm64 rootfs tarball (see `docs/RUNTIME.md`).

Reason: PRoot binaries are platform/ABI-specific and must be sourced and verified for legality/compatibility.
