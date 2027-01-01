package com.graphos.app.core

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * Safe core operations shared by GraphOS apps.
 *
 * Uses the Rust `libgraphos_core.so` when bundled and loadable; otherwise falls
 * back to equivalent pure-Kotlin logic so the app remains fully functional.
 */
object Core {
    val rustAvailable: Boolean get() = NativeBridge.isLoaded

    fun engineLabel(): String = if (rustAvailable) {
        "Rust native (${runCatching { NativeBridge.nativeVersion() }.getOrNull() ?: "0.11.0"})"
    } else {
        "Kotlin fallback"
    }

    fun sanitizeRelativePath(path: String): String? {
        if (rustAvailable) {
            return runCatching { NativeBridge.sanitizeRelativePath(path) }.getOrElse { null }
        }
        if (path.isEmpty() || path.length > 4096 || path.indexOf('\u0000') >= 0) return null
        val normalized = path.replace('\\', '/')
        if (normalized.startsWith("/")) return null
        val parts = mutableListOf<String>()
        for (segment in normalized.split('/')) {
            when (segment) {
                "", "." -> continue
                ".." -> return null
                else -> parts.add(segment)
            }
        }
        return parts.joinToString("/").takeIf { it.isNotEmpty() }
    }

    fun validatePackageName(name: String): Boolean {
        if (rustAvailable) {
            return runCatching { NativeBridge.validatePackageName(name) }.getOrDefault(false)
        }
        val t = name.trim()
        return t.isNotEmpty() && t.length <= 128 &&
            t.all { it.isAsciiLetterOrDigit() || it == '.' || it == '+' || it == '-' }
    }

    fun validateSha256Hex(value: String): Boolean {
        if (rustAvailable) {
            return runCatching { NativeBridge.validateSha256Hex(value) }.getOrDefault(false)
        }
        val t = value.trim()
        return t.length == 64 && t.all { it.isAsciiHexDigit() }
    }

    fun validateProotBind(spec: String): Boolean {
        if (rustAvailable) {
            return runCatching { NativeBridge.validateProotBind(spec) }.getOrDefault(false)
        }
        if (spec.isEmpty() || spec.length > 4096 || spec.indexOf('\u0000') >= 0) return false
        val parts = spec.split(':')
        if (parts.isEmpty() || parts.size > 2) return false
        return parts.all { it.startsWith("/") && !it.contains("..") }
    }

    fun manifestValue(text: String, key: String): String? {
        if (rustAvailable) {
            return runCatching { NativeBridge.manifestValue(text, key) }.getOrElse { null }
        }
        return text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
            }
            .lastOrNull { it.first == key }?.second
    }

    /** Returns null if the entry is safe, or a human-readable rejection reason. */
    fun checkArchiveEntry(
        entryName: String,
        linkTarget: String?,
        isSymlink: Boolean,
        isHardlink: Boolean,
        allowAbsoluteSymlinks: Boolean,
    ): String? {
        if (rustAvailable) {
            return runCatching {
                NativeBridge.checkArchiveEntry(
                    entryName, linkTarget, isSymlink, isHardlink, allowAbsoluteSymlinks
                )
            }.getOrElse { "core validation error: ${it.message}" }?.takeIf { it.isNotEmpty() }
        }
        val safe = sanitizeRelativePath(entryName) ?: return "unsafe path"
        if (safe.toByteArray().size > 4096) return "path too long"
        if (isSymlink) {
            val target = linkTarget?.takeIf { it.isNotEmpty() } ?: return "symlink target missing"
            if (target.toByteArray().size > 4096) return "symlink target too long"
            if (target.indexOf('\u0000') >= 0) return "symlink target contains NUL"
            if (target.startsWith("/") && !allowAbsoluteSymlinks) return "absolute symlink not allowed"
            if (!linkTargetStaysWithinRoot(safe, target)) return "symlink escapes root"
        }
        if (isHardlink) {
            val target = linkTarget?.takeIf { it.isNotEmpty() } ?: return "hardlink target missing"
            if (target.startsWith("/")) return "absolute hardlink not allowed"
            if (sanitizeRelativePath(target) == null) return "unsafe hardlink target"
        }
        return null
    }

    private fun linkTargetStaysWithinRoot(entrySafe: String, target: String): Boolean {
        if (target.length > 4096 || target.indexOf('\u0000') >= 0) return false
        val norm = target.replace('\\', '/')
        val resolved = ArrayDeque<String>()
        if (!norm.startsWith("/")) {
            val parent = entrySafe.substringBeforeLast('/', missingDelimiterValue = "")
            if (parent.isNotEmpty() && parent != entrySafe) {
                for (part in parent.split('/')) {
                    if (part.isNotEmpty() && part != "." && part != "..") resolved.addLast(part)
                }
            }
        }
        for (part in norm.split('/')) {
            when (part) {
                "", "." -> continue
                ".." -> if (resolved.removeLastOrNull() == null) return false
                else -> resolved.addLast(part)
            }
        }
        return resolved.isNotEmpty()
    }

    /**
     * Streaming SHA-256 of a file. Uses the native incremental Rust hasher when
     * available; falls back to java.security.MessageDigest otherwise.
     */
    fun sha256OfFile(file: File, onBytes: ((Long) -> Unit)? = null): String {
        if (rustAvailable) {
            val handle = runCatching { NativeBridge.sha256New() }.getOrDefault(0L)
            if (handle > 0L) {
                var owned = true
                try {
                    FileInputStream(file).use { input ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            val slice = if (read == buf.size) buf else buf.copyOf(read)
                            check(NativeBridge.sha256Update(handle, slice)) { "Native SHA-256 update failed" }
                            done += read
                            onBytes?.invoke(done)
                        }
                    }
                    val digest = NativeBridge.sha256Final(handle)
                    owned = false
                    return requireNotNull(digest) { "Native SHA-256 finalization failed" }
                } finally {
                    if (owned) runCatching { NativeBridge.sha256Free(handle) }
                }
            }
        }
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(64 * 1024)
            var done = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
                done += read
                onBytes?.invoke(done)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

private fun Char.isAsciiLetterOrDigit(): Boolean =
    this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

private fun Char.isAsciiHexDigit(): Boolean =
    this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
