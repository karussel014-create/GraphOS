# Limitations (honest)

- Not a ROM/kernel/root tool. Runs inside Android app sandbox.
- Ubuntu rootfs and PRoot are not bundled; user must provide trusted binaries.
- Terminal is not a full PTY emulator yet (line-based). Interactive full-screen programs may misbehave.
- Linux GUI/XFCE not included in this build.
- Archive manager is placeholder to avoid unsafe/incomplete extraction.
- Apt/package actions depend on real runtime/network and may fail under PRoot.
- System-wide process/network controls are limited by Android.
