package com.graphos.app.core

/**
 * JNI bindings to `libgraphos_core.so` (built from `core-rust`).
 *
 * Callers should prefer [Core], which falls back to a pure-Kotlin implementation
 * when the native library is not present in the APK.
 */
object NativeBridge {
    @Volatile
    private var loaded = false

    init {
        loaded = runCatching { System.loadLibrary("graphos_core") }.isSuccess
    }

    val isLoaded: Boolean get() = loaded

    external fun nativeVersion(): String?
    external fun sanitizeRelativePath(path: String): String?
    external fun validatePackageName(name: String): Boolean
    external fun validateSha256Hex(value: String): Boolean
    external fun validateProotBind(spec: String): Boolean
    external fun manifestValue(text: String, key: String): String?
    external fun checkArchiveEntry(
        name: String,
        link: String?,
        isSymlink: Boolean,
        isHardlink: Boolean,
        allowAbsoluteSymlinks: Boolean,
    ): String?

    external fun sha256New(): Long
    external fun sha256Update(handle: Long, data: ByteArray): Boolean
    external fun sha256Final(handle: Long): String?
    external fun sha256Free(handle: Long)
}
