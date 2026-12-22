package com.example.data

import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class MusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val previewUrl: String,
    val artworkUrl: String = "",
    val durationSec: Int = 30,
    val isOriginal: Boolean = false
) {
    val displayLabel: String
        get() = if (artist.isNotBlank()) "$title · $artist" else title
}

object MusicRepository {

    val fallbackTracks: List<MusicTrack> = listOf(
        MusicTrack(
            id = "orig_nordic_drift",
            title = "Nordic Drift",
            artist = "VIBE Original Audio",
            previewUrl = "",
            durationSec = 30,
            isOriginal = true
        ),
        MusicTrack(
            id = "orig_midnight_echo",
            title = "Midnight Echo",
            artist = "VIBE Lo-Fi Cuts",
            previewUrl = "",
            durationSec = 30,
            isOriginal = true
        ),
        MusicTrack(
            id = "orig_sunday_ceramic",
            title = "Sunday Ceramic",
            artist = "VIBE Acoustic",
            previewUrl = "",
            durationSec = 30,
            isOriginal = true
        ),
        MusicTrack(
            id = "orig_warm_oak",
            title = "Warm Oak",
            artist = "VIBE Ambient",
            previewUrl = "",
            durationSec = 30,
            isOriginal = true
        )
    )

    val trendingQueries: List<Pair<String, String>> = listOf(
        "Trending" to "indie pop acoustic",
        "Bollywood" to "arijit singh",
        "Lo-Fi" to "lofi chill beats",
        "Pop" to "pop hits",
        "Chill" to "ambient chill",
        "Acoustic" to "acoustic guitar",
        "Indie" to "indie rock"
    )

    /**
     * Searches the official, zero-API-key iTunes Search API for legal 30-second AAC/M4A previews.
     * Falls back cleanly to VIBE original audio entries if offline or no playable previews match.
     */
    suspend fun searchTracks(rawQuery: String, limit: Int = 20): Result<List<MusicTrack>> =
        withContext(Dispatchers.IO) {
            val query = rawQuery.trim().ifBlank { "indie pop acoustic" }
            val result = runCatching {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val url = URL("https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=$limit")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "VIBE-Android/1.0")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        error("Music search HTTP $code")
                    }
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val items = json.optJSONArray("results") ?: return@runCatching emptyList()
                    val parsed = mutableListOf<MusicTrack>()
                    for (i in 0 until items.length()) {
                        val obj = items.optJSONObject(i) ?: continue
                        val preview = obj.optString("previewUrl", "").trim()
                        val title = obj.optString("trackName", "").trim()
                        if (preview.isBlank() || title.isBlank()) continue
                        val safePreview = if (preview.startsWith("http://")) {
                            preview.replaceFirst("http://", "https://")
                        } else preview
                        val artwork = obj.optString("artworkUrl100", "")
                            .replace("100x100bb", "200x200bb")
                        val trackId = obj.optLong("trackId", i.toLong()).toString()
                        parsed.add(
                            MusicTrack(
                                id = "itunes_$trackId",
                                title = title,
                                artist = obj.optString("artistName", "Unknown Artist").trim(),
                                previewUrl = safePreview,
                                artworkUrl = artwork,
                                durationSec = 30,
                                isOriginal = false
                            )
                        )
                    }
                    parsed
                } finally {
                    conn.disconnect()
                }
            }
            if (result.isSuccess) {
                Result.success(result.getOrDefault(emptyList()))
            } else {
                Result.failure(result.exceptionOrNull() ?: IllegalStateException("Offline"))
            }
        }
}

/**
 * Lightweight streaming MediaPlayer wrapper for legal 30-second song previews in Picker, Reels & Stories.
 * Always call [stop] / [release] inside DisposableEffect when leaving the screen.
 */
class MusicPreviewPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private var preparedUrl: String? = null
    var activeUrl: String? = null
        private set
    var isPrepared: Boolean = false
        private set

    fun play(
        url: String,
        looping: Boolean = false,
        muted: Boolean = false,
        onPrepared: () -> Unit = {},
        onCompleted: () -> Unit = {},
        onError: () -> Unit = {}
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            stop()
            return
        }
        if (activeUrl == cleanUrl && mediaPlayer != null && isPrepared) {
            runCatching {
                val mp = mediaPlayer ?: return@runCatching
                mp.isLooping = looping
                val vol = if (muted) 0f else 1f
                mp.setVolume(vol, vol)
                if (!mp.isPlaying) mp.start()
            }.onFailure {
                stop()
                onError()
            }
            return
        }

        stop()
        activeUrl = cleanUrl
        preparedUrl = cleanUrl
        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(cleanUrl)
                isLooping = looping
                setOnPreparedListener { player ->
                    if (preparedUrl != cleanUrl) {
                        runCatching { player.release() }
                        return@setOnPreparedListener
                    }
                    isPrepared = true
                    val vol = if (muted) 0f else 1f
                    player.setVolume(vol, vol)
                    runCatching { player.start() }
                    onPrepared()
                }
                setOnCompletionListener {
                    if (!looping) {
                        onCompleted()
                    }
                }
                setOnErrorListener { _, _, _ ->
                    if (preparedUrl == cleanUrl) {
                        stop()
                        onError()
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure {
            stop()
            onError()
        }
    }

    fun setMuted(muted: Boolean) {
        val vol = if (muted) 0f else 1f
        runCatching {
            if (isPrepared) mediaPlayer?.setVolume(vol, vol)
        }
    }

    fun pause() {
        runCatching {
            if (isPrepared && mediaPlayer?.isPlaying == true) mediaPlayer?.pause()
        }
    }

    fun progressFraction(): Float {
        return runCatching {
            val mp = mediaPlayer
            if (mp == null || !isPrepared) return 0f
            val duration = mp.duration
            if (duration <= 0) 0f else (mp.currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        }.getOrDefault(0f)
    }

    fun stop() {
        preparedUrl = null
        activeUrl = null
        isPrepared = false
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.release() }
        }
    }

    fun release() = stop()
}
