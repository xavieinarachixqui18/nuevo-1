package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.example.R

class ChristmasMusicPlayer(context: Context) {

    private val appContext = context.applicationContext
    private var mediaPlayer: MediaPlayer? = null
    private var isForeground: Boolean = false
    private var isEnabled: Boolean = true

    fun onStart() {
        isForeground = true
        syncPlayback()
    }

    fun onStop() {
        isForeground = false
        pausePlayback()
    }

    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        syncPlayback()
    }

    fun release() {
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    private fun syncPlayback() {
        if (!isForeground || !isEnabled) {
            pausePlayback()
            return
        }

        val player = ensurePlayer() ?: return
        runCatching {
            if (!player.isPlaying) {
                player.start()
            }
        }
    }

    private fun pausePlayback() {
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        }
    }

    private fun ensurePlayer(): MediaPlayer? {
        mediaPlayer?.let { return it }
        val player = MediaPlayer()
        return runCatching {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            appContext.resources.openRawResourceFd(R.raw.musica_navidena).use { afd ->
                player.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            player.prepare()
            player.isLooping = true
            player.setVolume(0.45f, 0.45f)
            player.setOnErrorListener { mp, _, _ ->
                runCatching { mp.release() }
                if (mediaPlayer === mp) {
                    mediaPlayer = null
                }
                true
            }
            mediaPlayer = player
            player
        }.onFailure {
            runCatching { player.release() }
        }.getOrNull()
    }
}
