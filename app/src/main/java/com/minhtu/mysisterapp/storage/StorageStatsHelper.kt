package com.minhtu.mysisterapp.storage

import android.content.Context
import com.minhtu.mysisterapp.bill.BillImageStorage
import java.io.File
import java.util.Locale

data class AppStorageStats(
    val imageBytes: Long,
    val otherDataBytes: Long
) {
    val totalBytes: Long get() = imageBytes + otherDataBytes

    val imagePercent: Float
        get() = if (totalBytes <= 0L) 0f else (imageBytes.toFloat() / totalBytes.toFloat()) * 100f

    val otherPercent: Float
        get() = if (totalBytes <= 0L) 0f else (otherDataBytes.toFloat() / totalBytes.toFloat()) * 100f
}

object StorageStatsHelper {

    fun calculate(context: Context): AppStorageStats {
        val imagesDir = BillImageStorage.getImagesDir(context)
        val imageBytes = folderSize(imagesDir)

        val dataDir = File(context.applicationInfo.dataDir)
        val dbBytes = folderSize(File(dataDir, "databases"))
        val prefsBytes = folderSize(File(dataDir, "shared_prefs"))
        val cacheBytes = folderSize(context.cacheDir)
        val otherFilesBytes = context.filesDir.listFiles()
            ?.filter { it.absolutePath != imagesDir.absolutePath }
            ?.sumOf { folderSize(it) }
            ?: 0L

        val otherDataBytes = dbBytes + prefsBytes + cacheBytes + otherFilesBytes
        return AppStorageStats(
            imageBytes = imageBytes,
            otherDataBytes = otherDataBytes
        )
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    private fun folderSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { folderSize(it) } ?: 0L
    }
}
