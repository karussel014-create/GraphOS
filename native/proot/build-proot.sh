#!/data/data/com.termux/files/usr/bin/bash
# Reproducible offline build of GraphOS's bundled PRoot + loader + libtalloc for arm64-v8a.
#
# Run inside Termux:
#   bash native/proot/build-proot.sh
#
# Output (packaged into APK because AndroidManifest sets extractNativeLibs=true):
#   app/src/main/jniLibs/arm64-v8a/libproot.so         (PRoot 5.1.107.80, PROOT_UNBUNDLE_LOADER build)
#   app/src/main/jniLibs/arm64-v8a/libproot-loader.so  (static ET_EXEC loader at 0x2000000000)
#   app/src/main/jniLibs/arm64-v8a/libtalloc.so        (Termux libtalloc with SONAME patched to libtalloc.so)
#
# Why named lib*.so? Android PackageManager extracts entries named lib/<abi>/*.so from the APK
# into nativeLibraryDir with label apk_data_file and mode 0755. On Android 10+ (targetSdk >= 29)
# SELinux forbids execve() of app_data_file binaries, so a PRoot loader extracted to filesDir or
# PROOT_TMP_DIR fails with EACCES. Keeping the loader in nativeLibraryDir makes execve() succeed.
set -euo pipefail

if [ -z "${PREFIX:-}" ]; then
  echo "PREFIX is not set. Run this script inside Termux." >&2
  exit 1
fi

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$HERE/../.." && pwd)"
OUT_DIR="$REPO_ROOT/app/src/main/jniLibs/arm64-v8a"
BUILD_DIR="$(mktemp -d "${TMPDIR:-$PREFIX/tmp}/graphos-proot-build.XXXXXX")"
trap 'rm -rf "$BUILD_DIR"' EXIT

echo "Copying clean source to $BUILD_DIR ..."
cp -r "$HERE/src" "$BUILD_DIR/src"
# Remove stale build artifacts if any.
find "$BUILD_DIR/src" \( -name '*.o' -o -name '*.d' -o -name 'build.h' -o -name 'loader-info.c' \) -delete
rm -f "$BUILD_DIR/src/proot" "$BUILD_DIR/src/loader/loader"

cd "$BUILD_DIR/src"
export PATH="$PREFIX/bin:$PATH"

# Export CFLAGS/CPPFLAGS via environment so GNUmakefile's `CFLAGS +=` / `CPPFLAGS +=` still
# run (command-line assignments would suppress those, including -DPROOT_UNBUNDLE_LOADER).
# The PROOT_UNBUNDLE_LOADER path is only a fallback when PROOT_LOADER env is unset; GraphOS
# always sets PROOT_LOADER to nativeLibraryDir/libproot-loader.so.
export CFLAGS="-fno-stack-protector -Wno-deprecated-non-prototype"
export CPPFLAGS="-I$PREFIX/include"
make -f GNUmakefile \
  CC=clang \
  PROOT_UNBUNDLE_LOADER=/nonexistent \
  LDFLAGS="-L$PREFIX/lib -ltalloc -Wl,-z,noexecstack" \
  proot

python3 - "$BUILD_DIR/src" "$OUT_DIR" "$PREFIX" <<'PYEOF'
import os, sys

build_src, out_dir, prefix = sys.argv[1], sys.argv[2], sys.argv[3]
os.makedirs(out_dir, exist_ok=True)

# 1. libproot.so: DT_NEEDED libtalloc.so.2 -> libtalloc.so, RUNPATH -> $ORIGIN
pdata = open(os.path.join(build_src, "proot"), "rb").read()
old_talloc = b"libtalloc.so.2\x00"
new_talloc = b"libtalloc.so\x00\x00\x00"
assert len(old_talloc) == len(new_talloc) and pdata.count(old_talloc) == 1
pdata = pdata.replace(old_talloc, new_talloc)
old_rp = b"/data/data/com.termux/files/usr/bin/../../usr/lib\x00"
new_rp = b"$ORIGIN\x00" + b"\x00" * (len(old_rp) - len(b"$ORIGIN\x00"))
if pdata.count(old_rp) == 1:
    pdata = pdata.replace(old_rp, new_rp)
open(os.path.join(out_dir, "libproot.so"), "wb").write(pdata)

# 2. libproot-loader.so: static freestanding loader
ldata = open(os.path.join(build_src, "loader/loader"), "rb").read()
open(os.path.join(out_dir, "libproot-loader.so"), "wb").write(ldata)

# 3. libtalloc.so: Termux libtalloc with SONAME patched to libtalloc.so
talloc_src = os.path.realpath(os.path.join(prefix, "lib/libtalloc.so.2"))
tdata = open(talloc_src, "rb").read()
assert tdata.count(old_talloc) == 1
tdata = tdata.replace(old_talloc, new_talloc)
old_trp = b"/data/data/com.termux/files/usr/lib\x00"
new_trp = b"$ORIGIN\x00" + b"\x00" * (len(old_trp) - len(b"$ORIGIN\x00"))
if tdata.count(old_trp) == 1:
    tdata = tdata.replace(old_trp, new_trp)
open(os.path.join(out_dir, "libtalloc.so"), "wb").write(tdata)

for name in ("libproot.so", "libproot-loader.so", "libtalloc.so"):
    p = os.path.join(out_dir, name)
    os.chmod(p, 0o644)
    print("Wrote", p, os.path.getsize(p), "bytes")
PYEOF
