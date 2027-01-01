# Build Guide (GraphOS 0.12.0)

## Environment
- Android SDK with platform 34 and build-tools 34.0.0
- JDK 17+ (tested with JDK 21)
- Gradle 8.9+/9.x (local Gradle works)
- Rust with `aarch64-linux-android` std for rebuilding the native core (optional;
  the prebuilt `libgraphos_core.so` is already in `app/src/main/jniLibs/arm64-v8a`)

## Termux / on-device
```bash
cd /data/data/com.termux/files/home/GraphOS
# uses local.properties sdk.dir
JAVA_HOME=$PREFIX/lib/jvm/java-21-openjdk ANDROID_HOME=$HOME/android-sdk gradle :app:assembleDebug
```
Or: `./scripts/build-debug.sh`

Output APK:
`app/build/outputs/apk/debug/app-debug.apk`

## Rust core
`./scripts/build-core.sh` runs the Rust unit tests, cross-compiles
`core-rust` for `aarch64-linux-android`, strips the library and installs it into
`app/src/main/jniLibs/arm64-v8a/`. If the native library is ever omitted,
`com.graphos.app.core.Core` transparently uses its Kotlin fallback.

## Jstudio / AIDE-style note
This project uses standard Gradle Kotlin DSL. If your IDE expects a wrapper, generate it on a machine with Gradle wrapper support or run with local `gradle`.
Shared storage (`/sdcard`) may block executable permissions; keep build in app-private/Termux home.

## Signing (release)
Do not hardcode secrets. Create a keystore and configure `~/.gradle/gradle.properties` or CI secrets, then add a release signingConfig.

## Known build note
AGP/Kotlin versions must be compatible with your local Gradle. This project is configured for AGP 8.9.1 / Kotlin 2.1.0; if your environment requires different versions, adjust `build.gradle.kts` consistently.
