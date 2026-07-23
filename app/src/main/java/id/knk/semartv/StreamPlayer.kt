package id.knk.semartv

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource

class StreamPlayer(
    context: Context,
    private val listener: Listener,
) {
    interface Listener {
        fun onBuffering(buffering: Boolean)
        fun onReady()
        fun onError(message: String)
        fun onEnded()
    }

    val player: ExoPlayer = ExoPlayer.Builder(context).build().apply {
        addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> listener.onBuffering(true)
                    Player.STATE_READY -> {
                        listener.onBuffering(false)
                        listener.onReady()
                    }
                    Player.STATE_ENDED -> listener.onEnded()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                listener.onError(error.message ?: "playback error")
            }
        })
    }

    fun play(url: String) {
        player.stop()
        val factory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("SemarTV/1.0 (Android TV)")
        val source = HlsMediaSource.Factory(factory)
            .createMediaSource(MediaItem.fromUri(url))
        player.setMediaSource(source)
        player.prepare()
        player.playWhenReady = true
    }

    fun stop() {
        player.stop()
        player.clearMediaItems()
    }

    fun release() {
        player.release()
    }
}
