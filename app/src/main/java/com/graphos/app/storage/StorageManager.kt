package com.graphos.app.storage

import android.content.Context
import android.os.Environment
import android.os.StatFs
import java.io.File

class StorageManager(private val context: Context) {
    fun appFilesDir(): File = context.filesDir
    fun appCacheDir(): File = context.cacheDir
    fun runtimeDir(): File = File(context.filesDir, "runtime")

    fun storageReport(): StorageReport {
        val stat = StatFs(context.filesDir.absolutePath)
        val total = stat.totalBytes
        val avail = stat.availableBytes
        return StorageReport(
            totalBytes = total,
            availableBytes = avail,
            usedBytes = (total - avail).coerceAtLeast(0),
            appFilesBytes = dirSize(context.filesDir),
            cacheBytes = dirSize(context.cacheDir),
            runtimeBytes = dirSize(runtimeDir())
        )
    }

    fun clearCache(): Long {
        val before = dirSize(context.cacheDir)
        context.cacheDir.deleteRecursively()
        context.cacheDir.mkdirs()
        return before
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var total = 0L
        file.listFiles()?.forEach { child ->
            total += if (child.isDirectory) dirSize(child) else child.length()
        }
        return total
    }
}

data class StorageReport(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long,
    val appFilesBytes: Long,
    val cacheBytes: Long,
    val runtimeBytes: Long
)
