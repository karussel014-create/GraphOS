package com.graphos.app.apps.archives

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.graphos.app.core.Core
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Paths

/**
 * Safe archive extraction and creation backed by `com.graphos.app.core.Core`
 * (Rust path/link validation with Kotlin fallback).
 */
object ArchiveEngine {
    data class ExtractReport(val entries: Int, val files: Int, val skipped: Int, val warnings: List<String>)

    fun inspectName(name: String): String? {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> "TAR.GZ"
            lower.endsWith(".tar.xz") || lower.endsWith(".txz") -> "TAR.XZ"
            lower.endsWith(".tar") -> "TAR"
            lower.endsWith(".zip") -> "ZIP"
            else -> null
        }
    }

    /** Extracts an archive from `source` into a fresh private staging directory. */
    @Suppress("DEPRECATION")
    fun extractToStaging(source: File, staging: File, onEntry: (Int) -> Unit = {}): ExtractReport {
        require(!staging.exists()) { "Staging directory already exists" }
        staging.mkdirs()
        val format = inspectName(source.name) ?: error("Unsupported archive: ${source.name}. Use .tar, .tar.gz, .tgz, .tar.xz, .txz or .zip")
        val warnings = mutableListOf<String>()
        var entries = 0
        var files = 0
        var skipped = 0

        BufferedInputStream(FileInputStream(source)).use { raw ->
            when (format) {
                "ZIP" -> ZipArchiveInputStream(raw).use { zip ->
                    var e = zip.nextZipEntry
                    while (e != null) {
                        val isSym = e.isUnixSymlink
                        // In ZIP archives the symlink target is stored as the entry body.
                        val linkText = if (isSym) runCatching { zip.readBytes().toString(Charsets.UTF_8) }.getOrNull() else null
                        val reason = Core.checkArchiveEntry(
                            entryName = e.name,
                            linkTarget = linkText,
                            isSymlink = isSym,
                            isHardlink = false,
                            allowAbsoluteSymlinks = false,
                        )
                        if (reason != null) {
                            warnings += "Rejected '${e.name}': $reason"
                            skipped++
                        } else {
                            val safe = Core.sanitizeRelativePath(e.name)!!
                            val out = safeFile(staging, safe)
                            if (e.isDirectory) {
                                out.mkdirs()
                            } else if (isSym) {
                                createSafeSymlink(staging, out, linkText.orEmpty(), warnings)
                            } else {
                                writeFile(out) { zip.copyTo(it) }
                                files++
                            }
                        }
                        entries++
                        if (entries % 100 == 0) onEntry(entries)
                        e = zip.nextZipEntry
                    }
                }
                else -> {
                    val compressed: InputStream = when (format) {
                        "TAR.GZ" -> GzipCompressorInputStream(raw)
                        "TAR.XZ" -> XZCompressorInputStream(raw)
                        else -> raw
                    }
                    TarArchiveInputStream(compressed).use { tar ->
                        var e = tar.nextTarEntry
                        while (e != null) {
                            val reason = Core.checkArchiveEntry(
                                entryName = e.name,
                                linkTarget = e.linkName,
                                isSymlink = e.isSymbolicLink,
                                isHardlink = e.isLink,
                                allowAbsoluteSymlinks = false,
                            )
                            if (reason != null) {
                                warnings += "Rejected '${e.name}': $reason"
                                skipped++
                            } else {
                                val safe = Core.sanitizeRelativePath(e.name)!!
                                val out = safeFile(staging, safe)
                                if (e.isDirectory) {
                                    out.mkdirs()
                                } else if (e.isSymbolicLink) {
                                    createSafeSymlink(staging, out, e.linkName.orEmpty(), warnings)
                                } else if (e.isLink) {
                                    createSafeHardlink(staging, out, e.linkName.orEmpty(), warnings)
                                } else {
                                    writeFile(out) { tar.copyTo(it) }
                                    files++
                                }
                            }
                            entries++
                            if (entries % 100 == 0) onEntry(entries)
                            e = tar.nextTarEntry
                        }
                    }
                }
            }
        }
        return ExtractReport(entries, files, skipped, warnings)
    }

    private fun safeFile(root: File, safeRelative: String): File {
        val out = File(root, safeRelative)
        val rootCanon = root.canonicalPath
        val outCanon = out.canonicalPath
        require(outCanon == rootCanon || outCanon.startsWith("$rootCanon${File.separator}")) {
            "Unsafe archive entry escapes destination: $safeRelative"
        }
        return out
    }

    private fun writeFile(out: File, copy: (OutputStream) -> Unit) {
        out.parentFile?.mkdirs()
        if (out.exists()) out.delete()
        FileOutputStream(out).use { copy(it) }
    }

    private fun createSafeSymlink(root: File, out: File, link: String, warnings: MutableList<String>) {
        // Core already checked lexical containment; verify canonical resolution too.
        val resolved = if (link.startsWith("/")) {
            File(root, link.trimStart('/')).canonicalFile
        } else {
            File(out.parentFile ?: root, link).canonicalFile
        }
        if (!resolved.path.startsWith(root.canonicalPath)) {
            warnings += "Rejected symlink '${out.name}' -> '$link' (escapes destination)"
            return
        }
        out.parentFile?.mkdirs()
        runCatching {
            Files.deleteIfExists(out.toPath())
            Files.createSymbolicLink(out.toPath(), Paths.get(link))
        }.onFailure { warnings += "Could not create symlink '${out.name}': ${it.message}" }
    }

    private fun createSafeHardlink(root: File, out: File, link: String, warnings: MutableList<String>) {
        val target = File(root, link.trimStart('/'))
        val rootCanon = root.canonicalPath
        if (!target.canonicalPath.startsWith(rootCanon) || !target.exists()) {
            warnings += "Rejected hardlink '${out.name}' -> '$link'"
            return
        }
        out.parentFile?.mkdirs()
        runCatching {
            Files.deleteIfExists(out.toPath())
            Files.createLink(out.toPath(), target.toPath())
        }.onFailure { warnings += "Could not create hardlink '${out.name}': ${it.message}" }
    }

    /** Copies a staged extraction tree into a user-selected SAF folder, never overwriting existing files. */
    fun exportStagingToSaf(
        context: Context,
        staging: File,
        destination: Uri,
        onProgress: (Int) -> Unit = {},
    ): Pair<Int, Int> {
        val resolver = context.contentResolver
        val root = DocumentFile.fromTreeUri(context, destination)
            ?: error("Could not open destination folder")
        var copied = 0
        var conflicts = 0
        fun walk(dir: File, doc: DocumentFile) {
            val children = dir.listFiles() ?: return
            for (child in children) {
                val safe = Core.sanitizeRelativePath(child.name) ?: continue
                if (child.isDirectory) {
                    val existing = doc.findFile(safe)
                    val next = if (existing != null && existing.isDirectory) existing else doc.createDirectory(safe)
                        ?: error("Could not create folder $safe")
                    walk(child, next)
                } else if (child.isFile) {
                    if (doc.findFile(safe) != null) {
                        conflicts++
                        continue
                    }
                    val out = doc.createFile("application/octet-stream", safe)
                        ?: error("Could not create file $safe")
                    resolver.openOutputStream(out.uri).use { os ->
                        check(os != null) { "Could not open output for $safe" }
                        FileInputStream(child).use { it.copyTo(os) }
                    }
                    copied++
                    onProgress(copied)
                }
            }
        }
        walk(staging, root)
        return copied to conflicts
    }

    /** Creates a safe .tar, .tar.gz or .zip from a user-selected SAF folder. */
    fun createFromSaf(
        context: Context,
        source: Uri,
        output: OutputStream,
        format: String,
        onEntry: (Int) -> Unit = {},
    ): Int {
        val resolver = context.contentResolver
        val root = DocumentFile.fromTreeUri(context, source)
            ?: error("Could not open source folder")
        var tarOut: TarArchiveOutputStream? = null
        var zipOut: ZipArchiveOutputStream? = null
        var count = 0
        fun addDir(doc: DocumentFile, prefix: String) {
            for (child in doc.listFiles()) {
                val name = child.name ?: continue
                val safe = Core.sanitizeRelativePath(name) ?: error("Unsafe entry name: $name")
                val rel = if (prefix.isEmpty()) safe else "$prefix/$safe"
                if (child.isDirectory) {
                    when (format) {
                        "ZIP" -> {
                            val z = zipOut ?: error("ZIP output not ready")
                            z.putArchiveEntry(ZipArchiveEntry("$rel/"))
                            z.closeArchiveEntry()
                        }
                        else -> {
                            val e = TarArchiveEntry("$rel/").apply { size = 0; setMode(0b001_110_101) }
                            tarOut!!.putArchiveEntry(e)
                            tarOut!!.closeArchiveEntry()
                        }
                    }
                    count++
                    addDir(child, rel)
                    if (count % 100 == 0) onEntry(count)
                } else if (child.isFile) {
                    when (format) {
                        "ZIP" -> {
                            val e = ZipArchiveEntry(rel)
                            zipOut!!.putArchiveEntry(e)
                            resolver.openInputStream(child.uri).use { input ->
                                check(input != null) { "Could not read $rel" }
                                input.copyTo(zipOut!!)
                            }
                            zipOut!!.closeArchiveEntry()
                        }
                        else -> {
                            val size = child.length()
                            val e = TarArchiveEntry(rel).apply { this.size = size; setMode(0b001_100_100) }
                            tarOut!!.putArchiveEntry(e)
                            resolver.openInputStream(child.uri).use { input ->
                                check(input != null) { "Could not read $rel" }
                                input.copyTo(tarOut!!)
                            }
                            tarOut!!.closeArchiveEntry()
                        }
                    }
                    count++
                    if (count % 100 == 0) onEntry(count)
                }
            }
        }

        try {
            when (format) {
                "ZIP" -> zipOut = ZipArchiveOutputStream(output)
                "TAR.GZ" -> tarOut = TarArchiveOutputStream(GzipCompressorOutputStream(output))
                else -> tarOut = TarArchiveOutputStream(output)
            }
            addDir(root, "")
            tarOut?.finish()
            zipOut?.finish()
        } finally {
            tarOut?.close()
            zipOut?.close()
        }
        return count
    }
}
