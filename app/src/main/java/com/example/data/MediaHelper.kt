package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object MediaHelper {

    suspend fun compressAndSaveImage(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val mediaDir = File(context.filesDir, "vibe_media").apply { mkdirs() }
            val outFile = File(mediaDir, "img_${UUID.randomUUID()}.jpg")

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }

            val maxDim = 1280
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@withContext null

            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            bitmap.recycle()
            outFile.toURI().toString()
        }.getOrNull()
    }

    /**
     * Compresses an image into a compact, properly oriented JPEG data URI safe for Firestore
     * documents (strictly <= 260,000 chars, well under Firestore's 1 MiB limit and security rules).
     */
    suspend fun compressImageToDataUri(context: Context, uri: Uri, maxDim: Int = 640): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

                val orientationDegrees = readExifRotationDegrees(context, uri)

                var sampleSize = 1
                while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                var baseBitmap = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: return@withContext null

                if (orientationDegrees != 0f) {
                    val matrix = android.graphics.Matrix().apply { postRotate(orientationDegrees) }
                    val rotated = Bitmap.createBitmap(
                        baseBitmap, 0, 0, baseBitmap.width, baseBitmap.height, matrix, true
                    )
                    if (rotated !== baseBitmap) baseBitmap.recycle()
                    baseBitmap = rotated
                }

                val dimAttempts = listOf(maxDim, 420, 320, 240).filter { it <= maxDim }.distinct()
                val qualities = listOf(76, 62, 48, 34, 24)
                var dataUri: String? = null

                for (targetDim in dimAttempts) {
                    val longest = maxOf(baseBitmap.width, baseBitmap.height)
                    val candidateBitmap = if (longest > targetDim) {
                        val scale = targetDim.toFloat() / longest.toFloat()
                        val scaledW = (baseBitmap.width * scale).toInt().coerceAtLeast(1)
                        val scaledH = (baseBitmap.height * scale).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(baseBitmap, scaledW, scaledH, true)
                    } else {
                        baseBitmap
                    }

                    for (q in qualities) {
                        val baos = ByteArrayOutputStream()
                        candidateBitmap.compress(Bitmap.CompressFormat.JPEG, q, baos)
                        val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                        val candidate = "data:image/jpeg;base64,$encoded"
                        if (candidate.length <= 260_000) {
                            dataUri = candidate
                            break
                        }
                    }

                    if (candidateBitmap !== baseBitmap) candidateBitmap.recycle()
                    if (dataUri != null) break
                }

                baseBitmap.recycle()
                dataUri
            }.getOrNull()
        }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = android.media.ExifInterface(stream)
            when (exif.getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL
            )) {
                android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)

    suspend fun copyVideoToInternal(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val mediaDir = File(context.filesDir, "vibe_media").apply { mkdirs() }
            val outFile = File(mediaDir, "vid_${UUID.randomUUID()}.mp4")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            outFile.toURI().toString()
        }.getOrNull()
    }

    fun newVoiceNoteFile(context: Context): File {
        val dir = File(context.filesDir, "vibe_voice").apply { mkdirs() }
        return File(dir, "voice_${UUID.randomUUID()}.m4a")
    }
}

class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startMs: Long = 0L

    fun start(): Boolean = runCatching {
        cancel()
        val file = MediaHelper.newVoiceNoteFile(context)
        currentFile = file
        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        mr.setAudioSource(MediaRecorder.AudioSource.MIC)
        mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        mr.setOutputFile(file.absolutePath)
        mr.prepare()
        mr.start()
        recorder = mr
        startMs = System.currentTimeMillis()
        true
    }.getOrDefault(false)

    fun stopAndGetResult(): Pair<String, Int>? {
        val file = currentFile ?: return null
        val elapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).toInt().coerceAtLeast(1)
        runCatching {
            recorder?.stop()
        }
        runCatching {
            recorder?.release()
        }
        recorder = null
        currentFile = null
        return if (file.exists() && file.length() > 0) {
            file.toURI().toString() to elapsedSec
        } else {
            null
        }
    }

    fun cancel() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        currentFile?.delete()
        currentFile = null
    }
}

class VoiceNotePlayer {
    private var player: MediaPlayer? = null
    var activeUri: String? = null
        private set

    fun toggle(context: Context, uriString: String, onFinished: () -> Unit): Boolean {
        if (activeUri == uriString && player?.isPlaying == true) {
            stop()
            return false
        }
        stop()
        return runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(context, Uri.parse(uriString))
                setOnCompletionListener {
                    stop()
                    onFinished()
                }
                prepare()
                start()
            }
            player = mp
            activeUri = uriString
            true
        }.getOrDefault(false)
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        activeUri = null
    }
}
