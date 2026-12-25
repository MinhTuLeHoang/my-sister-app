package com.minhtu.mysisterapp.bill

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

/**
 * Copies user-selected images into private internal storage (`filesDir/bill_images`)
 * so the app never relies on the original gallery URI or external file permissions.
 *
 * Reads the source `content://` URI exactly ONCE into a local temp file before decoding
 * bounds, bitmap, and EXIF metadata — avoiding double-stream failures on Samsung/OEM pickers.
 */
object BillImageStorage {

    private const val DIR_NAME = "bill_images"
    private const val MAX_DIMENSION_PX = 1280
    private const val JPEG_QUALITY = 82

    fun getImagesDir(context: Context): File {
        return File(context.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    fun copyAndCompressImage(context: Context, sourceUri: Uri): Result<String> = runCatching {
        val tempFile = File.createTempFile("bill_src_", ".tmp", context.cacheDir)
        try {
            copyUriToFile(context, sourceUri, tempFile)

            // First pass: decode bounds only from local temp file
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                throw IllegalStateException("Định dạng ảnh không được hỗ trợ hoặc tệp bị lỗi.")
            }

            val sampleSize = calculateInSampleSize(
                boundsOpts.outWidth,
                boundsOpts.outHeight,
                MAX_DIMENSION_PX
            )

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(tempFile.absolutePath, decodeOpts)
                ?: throw IllegalStateException("Không thể giải mã ảnh đã chọn.")

            val rotated = rotateIfNeeded(tempFile, decoded)
            val scaled = scaleDownIfNeeded(rotated, MAX_DIMENSION_PX)

            val destFile = File(getImagesDir(context), "bill_${UUID.randomUUID()}.jpg")
            FileOutputStream(destFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }

            if (scaled !== rotated) scaled.recycle()
            if (rotated !== decoded) rotated.recycle()
            decoded.recycle()

            destFile.absolutePath
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun copyUriToFile(context: Context, sourceUri: Uri, destFile: File) {
        val resolver = context.contentResolver
        val openedStream = runCatching { resolver.openInputStream(sourceUri) }.getOrNull()
        if (openedStream != null) {
            openedStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (destFile.length() > 0L) return
        }

        // Fallback: try ParcelFileDescriptor directly (helps on some OEM document/gallery providers)
        val pfd = runCatching { resolver.openFileDescriptor(sourceUri, "r") }.getOrNull()
            ?: throw IllegalStateException("Không thể đọc ảnh đã chọn.")
        pfd.use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
        }
        if (destFile.length() <= 0L) {
            throw IllegalStateException("Tệp ảnh trống hoặc không thể truy cập.")
        }
    }

    fun deleteImageFile(path: String) {
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }

    fun deleteImageFiles(paths: Collection<String>) {
        paths.forEach(::deleteImageFile)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        var w = width
        var h = height
        while (w > maxDim * 2 || h > maxDim * 2) {
            w /= 2
            h /= 2
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun rotateIfNeeded(imageFile: File, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(imageFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
