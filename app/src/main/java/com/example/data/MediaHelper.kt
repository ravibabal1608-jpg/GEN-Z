package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
