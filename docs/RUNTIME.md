# Runtime (Ubuntu + PRoot)

## Model
- Ubuntu rootfs is extracted to app-private storage: `files/runtime/rootfs/`
- PRoot binary is expected at: `files/runtime/bin/proot` (arm64)
- Runtime manifest: `files/runtime/manifest.properties`

## Manifest keys
```properties
ubuntu.version=Ubuntu 24.04 LTS arm64 (manual/manifest)
rootfs.archive=ubuntu-rootfs.tar.gz
rootfs.url=
rootfs.sha256=
```

## Install modes
1. **Manual/local import (supported):** copy a verified rootfs archive into `files/runtime/` and run Install/Import.
2. **URL download (supported by code):** set `rootfs.url` and `rootfs.sha256`.

## Validation
Runtime Manager runs:
- checks ABI/storage
- validates manifest keys and PRoot bind specs via the Rust core (`com.graphos.app.core.Core`)
- verifies SHA-256 when configured using the Rust core's streaming SHA-256 implementation
- validates every tar entry path and symlink/hardlink target via the Rust core before extraction
- runs `echo GRAPHOS_OK && uname -m && command -v bash` via PRoot

PRoot libraries (for example `libtalloc.so.2` needed by Termux's PRoot) can be
imported into `files/runtime/bin/` from Runtime Manager; that directory is added
to `LD_LIBRARY_PATH` for PRoot commands.

## Limitations
- No root, no systemd init, limited mounts/devices, kernel is Android host kernel.
- PRoot can be slower and some syscalls/programs may fail.
- No bundled binaries/rootfs in APK.
