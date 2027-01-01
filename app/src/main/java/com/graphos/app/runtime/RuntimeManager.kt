package com.graphos.app.runtime

import android.content.Context
import android.os.Build
import com.graphos.app.core.Core
import com.graphos.app.data.RuntimeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.TimeUnit

class RuntimeManager(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val runtimeDir: File get() = File(context.filesDir, "runtime")
    private val rootfsDir: File get() = File(runtimeDir, "rootfs")
    private val binDir: File get() = File(runtimeDir, "bin")
    private val manifestFile: File get() = File(runtimeDir, "manifest.properties")
    private val stateFile: File get() = File(runtimeDir, "state.properties")

    fun detectRuntime(): RuntimeState {
        val installed = rootfsDir.exists() && File(rootfsDir, "bin/bash").exists()
        val version = readProp(stateFile, "ubuntu.version", "")
        val err = readProp(stateFile, "last.error", "").ifEmpty { null }
        val proot = resolveProot()?.absolutePath ?: ""
        return RuntimeState(
            installed = installed,
            rootfsPath = if (installed) rootfsDir.absolutePath else "",
            prootPath = proot,
            ubuntuVersion = version,
            lastHealthCheck = readProp(stateFile, "last.health", "0").toLongOrNull() ?: 0L,
            lastError = err
        )
    }

    suspend fun installOrRepair(onProgress: (String, Float) -> Unit): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureDirs()
            val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
            if (!abi.contains("arm64")) error("Unsupported ABI: $abi. GraphOS runtime currently targets arm64-v8a.")
            val free = context.filesDir.usableSpace
            if (free < 1_500_000_000L) error("Low storage: ${(free / (1024 * 1024))} MB free. Need at least ~1.5 GB free for a minimal install.")

            val manifest = loadManifest()
            val url = manifest["rootfs.url"].orEmpty()
            val sha = manifest["rootfs.sha256"].orEmpty().lowercase()
            val version = manifest["ubuntu.version"].orEmpty().ifEmpty { "Ubuntu (custom rootfs)" }
            val archiveName = manifest["rootfs.archive"].orEmpty().ifEmpty { "ubuntu-rootfs.tar.gz" }

            if (url.isBlank()) {
                // Manual/local import mode
                val local = File(runtimeDir, archiveName)
                if (!local.exists()) {
                    writeProp(stateFile, mapOf("ubuntu.version" to version, "last.error" to "No rootfs URL configured. Place $archiveName in ${runtimeDir.absolutePath} and retry."))
                    error(
                        "No rootfs URL configured. To install: put a verified Ubuntu arm64 rootfs archive named '$archiveName' in ${runtimeDir.absolutePath} (or set rootfs.url in ${manifestFile.absolutePath}), then retry. " +
                        "This build does not bundle a rootfs to keep APK small."
                    )
                }
                onProgress("Verifying local rootfs archive...", 0.2f)
                if (sha.isNotBlank()) verifySha256(local, sha)
                extractArchive(local, rootfsDir, onProgress)
            } else {
                val archive = File(runtimeDir, archiveName)
                download(url, archive, onProgress)
                if (sha.isNotBlank()) {
                    onProgress("Verifying checksum...", 0.72f)
                    verifySha256(archive, sha)
                } else {
                    onProgress("No checksum configured (not recommended)...", 0.72f)
                }
                extractArchive(archive, rootfsDir, onProgress)
            }

            onProgress("Configuring runtime...", 0.9f)
            writeResolvConf()
            ensureProotShim()
            writeProp(stateFile, mapOf("ubuntu.version" to version, "last.error" to "", "installed.at" to System.currentTimeMillis().toString()))

            onProgress("Validating shell...", 0.96f)
            val check = runInRuntime("echo GRAPHOS_OK && uname -m && command -v bash", timeoutMs = 15000)
            if (!check.ok || !check.output.contains("GRAPHOS_OK")) {
                val msg = "Runtime extracted but validation failed: ${check.output.ifBlank { check.error }}"
                writeProp(stateFile, mapOf("ubuntu.version" to version, "last.error" to msg))
                error(msg)
            }
            onProgress("Ready", 1f)
            "Ubuntu runtime installed. ${check.output.lines().firstOrNull { it.contains("GRAPHOS_OK") }?.let { "Shell OK." } ?: "Validated."}"
        }
    }

    suspend fun healthCheck(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val state = detectRuntime()
            if (!state.installed) error("Runtime not installed.")
            val proot = resolveProot() ?: error("Bundled PRoot missing from nativeLibraryDir. Reinstall the GraphOS APK.")
            val r = runInRuntime("echo HEALTH_OK && id -u && uname -m && command -v apt-get || true", timeoutMs = 20000)
            writeProp(stateFile, mapOf("last.health" to System.currentTimeMillis().toString(), "last.error" to if (r.ok) "" else r.output))
            if (!r.ok || !r.output.contains("HEALTH_OK")) error(r.output.ifBlank { r.error.ifBlank { "Unknown health check failure" } })
            "Health OK. proot=${proot.name} (${proot.parent})\n${r.output.trim()}"
        }
    }

    fun resolveProot(): File? {
        // Prefer the bundled PRoot in nativeLibraryDir: it lives on an apk_data_file
        // mount, so Android's execve() SELinux rule allows executing it, and it is
        // built to honor PROOT_LOADER (pointing at bundled libproot-loader.so).
        // Binaries imported into filesDir (app_data_file) cannot be execve()'d on
        // Android 10+ for apps targeting API 29+.
        val nativeProot = File(context.applicationInfo.nativeLibraryDir, "libproot.so")
        if (nativeProot.exists() && nativeProot.isFile) return nativeProot
        val legacy = File(binDir, "proot")
        if (legacy.exists() && legacy.isFile) return legacy
        return null
    }

    private fun configureProotEnv(pb: ProcessBuilder) {
        // Termux's LD_PRELOAD (termux-exec) hooks execve and breaks proot execve handling.
        pb.environment().remove("LD_PRELOAD")
        val tmpDir = File(runtimeDir, "tmp").apply { mkdirs() }
        pb.environment()["PROOT_TMP_DIR"] = tmpDir.absolutePath
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        // nativeDir first so our patched libtalloc.so resolves before any user-imported libs.
        val ld = listOf(nativeDir.absolutePath, binDir.absolutePath)
            .filter { File(it).exists() }
            .distinct()
            .joinToString(":")
        if (ld.isNotEmpty()) pb.environment()["LD_LIBRARY_PATH"] = ld
        // The loader must live on an executable mount (apk_data_file), i.e. nativeLibraryDir.
        val loader = listOf(
            File(nativeDir, "libproot-loader.so"),
            File(binDir, "libproot-loader.so")
        ).firstOrNull { it.exists() && it.isFile }
        if (loader != null) pb.environment()["PROOT_LOADER"] = loader.absolutePath
        else pb.environment().remove("PROOT_LOADER")
    }

    private fun validatedBinds(): List<String> {
        val tmpDir = File(runtimeDir, "tmp").apply { mkdirs() }
        return listOf(
            "/dev", "/proc", "/sys",
            "${tmpDir.absolutePath}:/tmp",
            "${context.filesDir.absolutePath}:/mnt/graphos",
        ).filter { Core.validateProotBind(it) }
    }

    fun runInRuntime(command: String, timeoutMs: Long = 30000): ExecResult {
        val state = detectRuntime()
        if (!state.installed) return ExecResult(false, "", "Ubuntu rootfs is not installed.", -1)
        runCatching { writeResolvConf() }
        val proot = resolveProot() ?: return ExecResult(false, "", "Bundled PRoot (libproot.so) is missing from nativeLibraryDir.", -1)
        if (!proot.canExecute()) proot.setExecutable(true)

        val cmd = mutableListOf(
            proot.absolutePath,
            "-r", rootfsDir.absolutePath,
            "-0",
            "-w", "/root",
        )
        cmd.addAll(validatedBinds().flatMap { listOf("-b", it) })
        cmd.addAll(listOf(
            "/usr/bin/env", "-i",
            "HOME=/root",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "TERM=xterm-256color",
            "LANG=C.UTF-8",
            "TMPDIR=/tmp",
            "/bin/bash", "-lc", command
        ))

        return try {
            val pb = ProcessBuilder(cmd)
            pb.directory(rootfsDir)
            pb.redirectErrorStream(true)
            configureProotEnv(pb)
            val p = pb.start()
            // Drain stdout on a separate thread so a timeout cannot deadlock on a full pipe.
            val out = StringBuilder()
            val reader = Thread {
                runCatching {
                    p.inputStream.bufferedReader().use { br ->
                        var line: String?
                        while (br.readLine().also { line = it } != null) {
                            synchronized(out) { out.appendLine(line) }
                        }
                    }
                }
            }
            reader.isDaemon = true
            reader.start()
            val finished = p.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                p.destroyForcibly()
                reader.join(1000)
                ExecResult(false, synchronized(out) { out.toString() }, "Command timed out", -1)
            } else {
                reader.join(2000)
                val output = synchronized(out) { out.toString() }
                val code = p.exitValue()
                ExecResult(code == 0, output, if (code == 0) "" else "Exit $code", code)
            }
        } catch (e: Exception) {
            ExecResult(false, "", e.message ?: "Failed to start process", -1)
        }
    }

    fun buildShellProcess(command: String? = null): ProcessBuilder {
        val proot = resolveProot()
        val installed = File(rootfsDir, "bin/bash").exists()
        return if (installed && proot != null) {
            runCatching { writeResolvConf() }
            val args = mutableListOf(
                proot.absolutePath,
                "-r", rootfsDir.absolutePath,
                "-0",
                "-w", "/root",
            )
            args.addAll(validatedBinds().flatMap { listOf("-b", it) })
            args.addAll(listOf(
                "/usr/bin/env", "-i",
                "HOME=/root",
                "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
                "TERM=xterm-256color",
                "LANG=C.UTF-8",
                "TMPDIR=/tmp",
                "/bin/bash"
            ))
            if (command != null) args.addAll(listOf("-lc", command)) else args.add("-l")
            val pb = ProcessBuilder(args).directory(rootfsDir).redirectErrorStream(true)
            configureProotEnv(pb)
            pb
        } else {
            // Fallback to Android shell; honest about missing runtime
            val args = mutableListOf("/system/bin/sh")
            if (command != null) args.addAll(listOf("-c", command))
            ProcessBuilder(args).directory(context.filesDir).redirectErrorStream(true)
        }
    }

    fun runtimeStatusText(): String {
        val s = detectRuntime()
        return buildString {
            appendLine("installed=${s.installed}")
            appendLine("rootfs=${s.rootfsPath}")
            appendLine("proot=${s.prootPath}")
            appendLine("ubuntu=${s.ubuntuVersion}")
            appendLine("lastError=${s.lastError ?: ""}")
            appendLine("abi=${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("appFiles=${context.filesDir.absolutePath}")
            appendLine("runtimeDir=${runtimeDir.absolutePath}")
            appendLine("coreEngine=${Core.engineLabel()}")
        }
    }

    fun getRuntimeDirPath(): String = runtimeDir.absolutePath

    private fun queryDisplayName(uri: android.net.Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
            }
        }.getOrNull()
    }

    suspend fun importRootfsArchive(uri: android.net.Uri, displayName: String?): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureDirs()
            val rawName = (queryDisplayName(uri) ?: displayName ?: "ubuntu-rootfs.tar.gz")
                .substringAfterLast('/').substringAfterLast(':')
            val lower = rawName.lowercase()
            val safeName = when {
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") || lower.endsWith(".tar.xz") || lower.endsWith(".txz") || lower.endsWith(".tar") ->
                    rawName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                else -> "ubuntu-rootfs.tar.gz"
            }
            val dest = File(runtimeDir, safeName)
            // Copy to a .part file first so an interrupted pick never overwrites a good archive.
            val tmp = File(runtimeDir, "$safeName.part")
            context.contentResolver.openInputStream(uri).use { input ->
                if (input == null) error("Could not open selected file")
                FileOutputStream(tmp).use { out -> input.copyTo(out, bufferSize = 64 * 1024) }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            // Update manifest archive name and a sensible Ubuntu version label.
            val props = readProps(manifestFile).toMutableMap()
            props["rootfs.archive"] = safeName
            val verMatch = Regex("""(\d+\.\d+(?:\.\d+)?)""").find(safeName)?.groupValues?.get(1)
            if (verMatch != null && !props["ubuntu.version"].orEmpty().contains("24.04.3")) {
                props["ubuntu.version"] = "Ubuntu $verMatch LTS arm64"
            }
            manifestFile.writeText(props.entries.joinToString("\n") { "${it.key}=${it.value}" })
            "Imported ${dest.name} (${dest.length() / (1024 * 1024)} MB). Ready to extract and validate."
        }
    }

    private fun ensureDirs() {
        runtimeDir.mkdirs()
        binDir.mkdirs()
        File(runtimeDir, "tmp").mkdirs()
        if (!manifestFile.exists()) {
            manifestFile.writeText(
                """
                # GraphOS runtime manifest
                # Set rootfs.url to a trusted Ubuntu arm64 rootfs tarball URL and rootfs.sha256 to its SHA-256.
                # If rootfs.url is empty, place the archive in this folder and retry.
                ubuntu.version=Ubuntu 24.04 LTS arm64 (manual/manifest)
                rootfs.archive=ubuntu-rootfs.tar.gz
                rootfs.url=
                rootfs.sha256=
                """.trimIndent()
            )
        }
    }

    private fun loadManifest(): Map<String, String> {
        val fileProps = readProps(manifestFile)
        if (fileProps["rootfs.url"].orEmpty().isNotBlank()) return fileProps
        val bundled = runCatching {
            context.assets.open("runtime-manifest.template.properties").bufferedReader().use { raw ->
                raw.lineSequence().mapNotNull { line ->
                    val t = line.trim()
                    if (t.isEmpty() || t.startsWith("#")) null
                    else {
                        val idx = t.indexOf('=')
                        if (idx <= 0) null else t.substring(0, idx).trim() to t.substring(idx + 1).trim()
                    }
                }.toMap()
            }
        }.getOrDefault(emptyMap())
        // Merge: file overrides bundled defaults (including explicit blank to disable auto-download)
        return if (fileProps.isEmpty()) bundled else bundled + fileProps
    }

    fun readManifest(): Map<String, String> {
        ensureDirs()
        return loadManifest()
    }

    fun saveManifest(entries: Map<String, String>): Result<String> = runCatching {
        ensureDirs()
        val url = entries["rootfs.url"].orEmpty().trim()
        val sha = entries["rootfs.sha256"].orEmpty().trim().lowercase()
        val archive = entries["rootfs.archive"].orEmpty().trim().ifEmpty { "ubuntu-rootfs.tar.gz" }
        val version = entries["ubuntu.version"].orEmpty().trim().ifEmpty { "Ubuntu (custom rootfs)" }
        if (url.isNotBlank()) {
            val u = runCatching { java.net.URL(url) }.getOrElse { error("Invalid rootfs.url") }
            if (u.protocol !in listOf("http", "https")) error("rootfs.url must use http or https")
        }
        if (sha.isNotBlank() && !Core.validateSha256Hex(sha)) error("rootfs.sha256 must be a 64-character hex SHA-256")
        if (archive.contains('/') || archive.contains('\\')) error("rootfs.archive must be a file name")
        writeProp(manifestFile, mapOf(
            "ubuntu.version" to version,
            "rootfs.archive" to archive,
            "rootfs.url" to url,
            "rootfs.sha256" to sha
        ))
        "Saved manifest to ${manifestFile.absolutePath}"
    }

    fun cleanupPartialFiles(): Result<String> = runCatching {
        ensureDirs()
        val parts = runtimeDir.listFiles { f -> f.isFile && f.name.endsWith(".part") }?.toList().orEmpty()
        parts.forEach { it.delete() }
        "Removed ${parts.size} incomplete .part file(s)."
    }

    private fun writeResolvConf() {
        val etc = File(rootfsDir, "etc").apply { mkdirs() }
        // Ubuntu base tarballs symlink resolv.conf to ../run/systemd/resolve/stub-resolv.conf,
        // which is dangling in PRoot without systemd. Replace it with a real file.
        val resolv = File(etc, "resolv.conf")
        runCatching { Files.deleteIfExists(resolv.toPath()) }
        resolv.writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
        val hosts = File(etc, "hosts")
        if (!hosts.exists() || Files.isSymbolicLink(hosts.toPath())) {
            runCatching { Files.deleteIfExists(hosts.toPath()) }
            hosts.writeText("127.0.0.1 localhost graphos\n::1 localhost ip6-localhost\n")
        }
        val hostname = File(etc, "hostname")
        if (!hostname.exists()) hostname.writeText("graphos\n")
        val machineId = File(etc, "machine-id")
        if (!machineId.exists()) {
            machineId.writeText(java.util.UUID.randomUUID().toString().replace("-", "") + "\n")
        }
        listOf("root", "tmp", "dev", "proc", "sys", "run", "mnt/graphos").forEach {
            File(rootfsDir, it).mkdirs()
        }
        File(rootfsDir, "tmp").setWritable(true, false)
    }

    private fun ensureProotShim() {
        // no-op: proot is expected as binary. Keep bin dir.
        binDir.mkdirs()
    }

    private fun download(url: String, dest: File, onProgress: (String, Float) -> Unit) {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Download failed: HTTP ${resp.code}")
            val body = resp.body ?: error("Empty download response")
            val total = body.contentLength()
            val tmp = File(dest.parentFile, dest.name + ".part")
            BufferedInputStream(body.byteStream()).use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    var done = 0L
                    while (input.read(buf).also { read = it } != -1) {
                        out.write(buf, 0, read)
                        done += read
                        val p = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        onProgress("Downloading rootfs... ${(done / (1024 * 1024))} MB", 0.05f + p * 0.65f)
                    }
                }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        }
    }

    private fun verifySha256(file: File, expected: String) {
        if (!Core.validateSha256Hex(expected)) error("Invalid SHA-256 checksum in manifest: $expected")
        val actual = Core.sha256OfFile(file)
        if (actual != expected.lowercase()) error("Checksum mismatch. Expected $expected, got $actual")
    }

    private fun extractArchive(archive: File, target: File, onProgress: (String, Float) -> Unit) {
        onProgress("Extracting rootfs...", 0.75f)
        if (target.exists()) {
            // keep backup-safe: move old aside
            val old = File(target.parentFile, "rootfs.old-${System.currentTimeMillis()}")
            target.renameTo(old)
        }
        target.mkdirs()

        val name = archive.name.lowercase()
        val input = BufferedInputStream(FileInputStream(archive))
        val tarStream: TarArchiveInputStream = when {
            name.endsWith(".tar.gz") || name.endsWith(".tgz") -> TarArchiveInputStream(GzipCompressorInputStream(input))
            name.endsWith(".tar.xz") || name.endsWith(".txz") -> TarArchiveInputStream(XZCompressorInputStream(input))
            name.endsWith(".tar") -> TarArchiveInputStream(input)
            else -> {
                input.close()
                error("Unsupported archive format: ${archive.name}. Use .tar.gz, .tgz, .tar.xz, .txz or .tar")
            }
        }

        val basePath = target.canonicalPath
        val pendingHardlinks = mutableListOf<Pair<File, File>>()
        tarStream.use { tar ->
            @Suppress("DEPRECATION")
            var entry: TarArchiveEntry? = tar.nextEntry as? TarArchiveEntry
            var count = 0
            while (entry != null) {
                // Rust core validates paths and link targets against root escape.
                val reason = Core.checkArchiveEntry(
                    entryName = entry.name,
                    linkTarget = entry.linkName,
                    isSymlink = entry.isSymbolicLink,
                    isHardlink = entry.isLink,
                    allowAbsoluteSymlinks = true,
                )
                if (reason != null) error("Unsafe archive entry '${entry.name}': $reason")
                val safeName = Core.sanitizeRelativePath(entry.name) ?: error("Unsafe archive entry: ${entry.name}")
                val out = File(target, safeName)
                if (!out.canonicalPath.startsWith(basePath)) error("Unsafe archive entry: ${entry.name}")
                when {
                    entry.isDirectory -> {
                        if (out.exists() && !out.isDirectory) Files.deleteIfExists(out.toPath())
                        out.mkdirs()
                    }
                    entry.isSymbolicLink -> {
                        out.parentFile?.mkdirs()
                        val link = entry.linkName ?: ""
                        if (link.isNotBlank()) {
                            val resolved = if (link.startsWith("/")) {
                                File(target, link.trimStart('/')).canonicalFile
                            } else {
                                File(out.parentFile, link).canonicalFile
                            }
                            if (resolved.path.startsWith(basePath)) {
                                runCatching {
                                    Files.deleteIfExists(out.toPath())
                                    Files.createSymbolicLink(out.toPath(), Paths.get(link))
                                }
                            }
                        }
                    }
                    entry.isLink -> {
                        val link = entry.linkName?.replace('\\', '/')?.trimStart('/') ?: ""
                        val linkSafe = Core.sanitizeRelativePath(link)
                        if (linkSafe != null) {
                            out.parentFile?.mkdirs()
                            pendingHardlinks.add(out to File(target, linkSafe))
                        }
                    }
                    !entry.isDirectory && entry.isFile -> {
                        out.parentFile?.mkdirs()
                        Files.deleteIfExists(out.toPath())
                        FileOutputStream(out).use { fos -> tar.copyTo(fos) }
                        if (entry.mode and 0b001_000_000 != 0) out.setExecutable(true, false)
                        out.setReadable(true, false)
                    }
                    else -> {
                        // Character/block devices, FIFOs, etc. cannot be created without root;
                        // /dev and /proc are bound at runtime anyway.
                    }
                }
                count++
                if (count % 200 == 0) onProgress("Extracting rootfs... ($count entries)", 0.75f + (count.coerceAtMost(4000) / 4000f) * 0.12f)
                @Suppress("DEPRECATION")
                entry = tar.nextEntry as? TarArchiveEntry
            }
        }

        // Resolve hardlinks after all regular files exist (tar order is not guaranteed).
        onProgress("Linking and finalizing rootfs...", 0.89f)
        pendingHardlinks.forEach { (out, source) ->
            runCatching {
                if (source.exists() && source.canonicalPath.startsWith(basePath)) {
                    Files.deleteIfExists(out.toPath())
                    Files.createLink(out.toPath(), source.toPath())
                }
            }
        }
        writeResolvConf()

        // Remove any previous rootfs backup now that extraction succeeded.
        runtimeDir.listFiles { f -> f.isDirectory && f.name.startsWith("rootfs.old-") }?.forEach { old ->
            runCatching { old.deleteRecursively() }
        }
    }

    private fun readProps(file: File): Map<String, String> {
        if (!file.exists()) return emptyMap()
        return file.readLines().mapNotNull { line ->
            val t = line.trim()
            if (t.isEmpty() || t.startsWith("#")) null
            else {
                val idx = t.indexOf('=')
                if (idx <= 0) null else t.substring(0, idx).trim() to t.substring(idx + 1).trim()
            }
        }.toMap()
    }

    private fun readProp(file: File, key: String, default: String): String = readProps(file)[key] ?: default

    private fun writeProp(file: File, updates: Map<String, String>) {
        val current = readProps(file).toMutableMap()
        current.putAll(updates)
        file.parentFile?.mkdirs()
        file.writeText(current.entries.joinToString("\n") { "${it.key}=${it.value}" })
    }
}

data class ExecResult(val ok: Boolean, val output: String, val error: String, val exitCode: Int)
