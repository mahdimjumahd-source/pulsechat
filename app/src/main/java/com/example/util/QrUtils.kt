package com.example.util

import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

object QrUtils {
    private val ACCOUNT_ID_REGEX = Regex("PX-\\d{6}")

    fun inviteLinkFor(accountId: String): String =
        "pulsechat://add?id=$accountId"

    fun parseAccountId(raw: String): String? {
        val trimmed = raw.trim().uppercase()
        return ACCOUNT_ID_REGEX.find(trimmed)?.value
    }

    fun generateQrBitmap(content: String, sizePx: Int = 640): Bitmap {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.parseColor("#096E5E") else Color.WHITE
            }
        }
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }

    fun shareQrBitmap(context: Context, bitmap: Bitmap, accountId: String) {
        val dir = File(context.cacheDir, "qr").apply { mkdirs() }
        val file = File(dir, "pulsechat_${accountId}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "PulseChat ID: $accountId\n${inviteLinkFor(accountId)}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, accountId))
    }

    fun saveQrToGallery(context: Context, bitmap: Bitmap, accountId: String): Boolean {
        return try {
            val filename = "PulseChat_${accountId}.png"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PulseChat")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }
}

object MediaUtils {
    const val MAX_BASE64_LENGTH = 460_000 // Safely under 1MB Firestore document limit

    fun compressImageToBase64(context: Context, uri: Uri, maxDim: Int = 640): Pair<String, Int>? {
        return try {
            val original = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return null
            val scale = minOf(1f, maxDim.toFloat() / maxOf(original.width, original.height).toFloat())
            val w = maxOf(1, (original.width * scale).toInt())
            val h = maxOf(1, (original.height * scale).toInt())
            val resized = Bitmap.createScaledBitmap(original, w, h, true)
            var quality = 72
            var bytes: ByteArray
            do {
                val out = ByteArrayOutputStream()
                resized.compress(Bitmap.CompressFormat.JPEG, quality, out)
                bytes = out.toByteArray()
                quality -= 12
            } while (bytes.size > 220_000 && quality >= 28)
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (b64.length > MAX_BASE64_LENGTH) null else b64 to bytes.size
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun readSmallFileBase64(context: Context, uri: Uri): Triple<String, String, Long>? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            if (bytes.size > 340_000) return null
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            Triple(b64, mime, bytes.size.toLong())
        } catch (_: Exception) {
            null
        }
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            } ?: "attachment"
        } catch (_: Exception) {
            "attachment"
        }
    }

    /**
     * Reads an image URI from the Android clipboard and compresses it to JPEG Base64.
     * Returns (base64, byteSize, displayName) or null if no image is available.
     */
    fun readClipboardImageBase64(
        context: Context,
        maxDim: Int = 640,
        maxBase64Len: Int = MAX_BASE64_LENGTH,
    ): Triple<String, Int, String>? {
        return try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                ?: return null
            val clip = clipboard.primaryClip ?: return null
            if (clip.itemCount == 0) return null
            for (i in 0 until clip.itemCount) {
                val uri = clip.getItemAt(i).uri ?: continue
                val mime = context.contentResolver.getType(uri).orEmpty()
                val descHasImage = clip.description?.hasMimeType("image/*") == true
                if (!mime.startsWith("image/") && !descHasImage) continue

                val original = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                } ?: continue
                val scale = minOf(1f, maxDim.toFloat() / maxOf(original.width, original.height).toFloat())
                val w = maxOf(1, (original.width * scale).toInt())
                val h = maxOf(1, (original.height * scale).toInt())
                val resized = Bitmap.createScaledBitmap(original, w, h, true)
                var quality = 76
                var bytes: ByteArray
                do {
                    val out = ByteArrayOutputStream()
                    resized.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    bytes = out.toByteArray()
                    quality -= 12
                } while (bytes.size > 260_000 && quality >= 28 && maxBase64Len <= MAX_BASE64_LENGTH)
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (b64.length <= maxBase64Len) {
                    val name = resolveDisplayName(context, uri).takeIf { it != "attachment" }
                        ?: "pasted_${System.currentTimeMillis()}.jpg"
                    return Triple(b64, bytes.size, name)
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun saveBitmapToGallery(context: Context, bitmap: Bitmap, baseName: String = "PulseChat_AI"): Boolean {
        return try {
            val filename = "${baseName}_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PulseChat")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            } ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun shareBitmap(context: Context, bitmap: Bitmap, caption: String = "") {
        try {
            val dir = File(context.cacheDir, "media").apply { mkdirs() }
            val file = File(dir, "pulsechat_ai_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                if (caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, caption)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, caption.ifBlank { "PulseChat" }))
        } catch (_: Exception) {
        }
    }
}
