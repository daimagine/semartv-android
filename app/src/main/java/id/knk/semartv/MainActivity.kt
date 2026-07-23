package id.knk.semartv

import android.content.Context
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.ui.PlayerView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity(), StreamPlayer.Listener {

    private lateinit var playerView: PlayerView
    private lateinit var channelsPanel: LinearLayout
    private lateinit var spinner: TextView
    private lateinit var offline: TextView
    private lateinit var hint: TextView
    private lateinit var debugScroll: ScrollView
    private lateinit var debugText: TextView

    private var streamPlayer: StreamPlayer? = null
    private val handler = Handler(Looper.getMainLooper())

    private var channels: List<Channel> = emptyList()
    private var channelIndex = 0
    private var streamIndex = 0
    private var refreshFailureCount = 0
    private var debugVisible = false
    private var reconnectRunnable: Runnable? = null
    private var hideChannelsRunnable: Runnable? = null
    private var hideHintRunnable: Runnable? = null
    private var okLongPressRunnable: Runnable? = null
    private var okLongPressTriggered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        bindViews()
        streamPlayer = StreamPlayer(this, this).also { playerView.player = it.player }
        debugLog("Semar TV native started")

        ChannelRepository.load(this) { loaded ->
            channels = loaded
            debugLog("channels loaded", "${channels.size} channels")
            drawChannels()
            play()
        }
    }

    private fun bindViews() {
        playerView = findViewById(R.id.playerView)
        channelsPanel = findViewById(R.id.channelsPanel)
        spinner = findViewById(R.id.spinner)
        offline = findViewById(R.id.offline)
        hint = findViewById(R.id.hint)
        debugScroll = findViewById(R.id.debugScroll)
        debugText = findViewById(R.id.debugText)
    }

    private fun play() {
        showHint()
        debugLog("play", "ch=$channelIndex src=$streamIndex fails=$refreshFailureCount")

        if (refreshFailureCount >= MAX_REFRESH_FAILURES) {
            showSpinner(false)
            showOffline(true, getString(R.string.stream_unavailable))
            return
        }
        if (!isOnline()) {
            showSpinner(false)
            showOffline(true, getString(R.string.network_offline))
            return
        }
        showOffline(false)

        val channel = channels.getOrNull(channelIndex) ?: return
        val url = channel.urls.getOrNull(streamIndex) ?: return
        showSpinner(true)
        streamPlayer?.play(url)
    }

    private fun failover() {
        refreshFailureCount++
        debugLog("failover", "fails=$refreshFailureCount src=$streamIndex")

        if (refreshFailureCount >= MAX_REFRESH_FAILURES) {
            cancelReconnect()
            showSpinner(false)
            showOffline(true, getString(R.string.stream_unavailable))
            return
        }

        val channel = channels.getOrNull(channelIndex) ?: return
        streamIndex++
        if (streamIndex >= channel.urls.size) {
            streamIndex = 0
            refreshFailureCount = 0
            streamPlayer?.stop()
            scheduleReconnect()
            return
        }
        refreshFailureCount = 0
        streamPlayer?.stop()
        play()
    }

    private fun scheduleReconnect() {
        debugLog("reconnect", "in 2s")
        showSpinner(true)
        cancelReconnect()
        reconnectRunnable = Runnable {
            reconnectRunnable = null
            play()
        }
        handler.postDelayed(reconnectRunnable!!, RECONNECT_MS)
    }

    private fun cancelReconnect() {
        reconnectRunnable?.let { handler.removeCallbacks(it) }
        reconnectRunnable = null
    }

    private fun cycleSource(direction: Int) {
        val channel = channels.getOrNull(channelIndex) ?: return
        if (channel.urls.isEmpty()) return
        streamIndex = (streamIndex + direction + channel.urls.size) % channel.urls.size
        refreshFailureCount = 0
        streamPlayer?.stop()
        drawChannels()
        play()
    }

    private fun changeChannel(delta: Int) {
        if (channels.isEmpty()) return
        channelIndex = (channelIndex + delta + channels.size) % channels.size
        streamIndex = 0
        refreshFailureCount = 0
        streamPlayer?.stop()
        drawChannels()
        play()
    }

    private fun drawChannels() {
        channelsPanel.removeAllViews()
        channelsPanel.alpha = 1f
        val activeColor = ContextCompat.getColor(this, R.color.accent)
        val inactiveColor = ContextCompat.getColor(this, R.color.channel_inactive)

        channels.forEachIndexed { i, channel ->
            val tv = TextView(this).apply {
                text = channel.name
                textSize = 28f
                setPadding(0, dp(6), 0, dp(6))
                if (i == channelIndex) {
                    setTextColor(activeColor)
                    setTypeface(typeface, Typeface.BOLD)
                } else {
                    setTextColor(inactiveColor)
                }
            }
            channelsPanel.addView(tv)
        }
        scheduleHideChannels()
    }

    private fun scheduleHideChannels() {
        hideChannelsRunnable?.let { handler.removeCallbacks(it) }
        hideChannelsRunnable = Runnable { channelsPanel.animate().alpha(0f).setDuration(300).start() }
        handler.postDelayed(hideChannelsRunnable!!, CHANNELS_VISIBLE_MS)
    }

    private fun showHint() {
        hint.visibility = View.VISIBLE
        hideHintRunnable?.let { handler.removeCallbacks(it) }
        hideHintRunnable = Runnable { hint.visibility = View.GONE }
        handler.postDelayed(hideHintRunnable!!, HINT_VISIBLE_MS)
    }

    private fun showSpinner(show: Boolean) {
        spinner.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun showOffline(show: Boolean, message: String? = null) {
        if (message != null) offline.text = message
        offline.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun toggleDebug() {
        debugVisible = !debugVisible
        debugScroll.visibility = if (debugVisible) View.VISIBLE else View.GONE
    }

    private fun debugLog(msg: String, data: String? = null) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val line = if (data != null) "[$ts] $msg $data" else "[$ts] $msg"
        val current = debugText.text?.toString().orEmpty()
        val lines = (current + "\n" + line).trim().lines().takeLast(DEBUG_MAX_LINES)
        debugText.text = lines.joinToString("\n")
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onBuffering(buffering: Boolean) {
        runOnUiThread { showSpinner(buffering) }
    }

    override fun onReady() {
        runOnUiThread {
            refreshFailureCount = 0
            showSpinner(false)
            showOffline(false)
        }
    }

    override fun onError(message: String) {
        runOnUiThread {
            debugLog("player error", message)
            failover()
        }
    }

    override fun onEnded() {
        runOnUiThread { scheduleReconnect() }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event?.action != KeyEvent.ACTION_DOWN) {
            return super.onKeyDown(keyCode, event)
        }

        refreshFailureCount = 0

        when (keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                finish()
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                changeChannel(-1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                changeChannel(1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                cycleSource(-1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                cycleSource(1)
                return true
            }
            KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0,
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO,
            KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_TV -> {
                toggleDebug()
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (event.repeatCount == 0) {
                    okLongPressTriggered = false
                    cancelOkLongPress()
                    okLongPressRunnable = Runnable {
                        okLongPressTriggered = true
                        toggleDebug()
                    }
                    handler.postDelayed(okLongPressRunnable!!, OK_LONG_PRESS_MS)
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            cancelOkLongPress()
            if (!okLongPressTriggered) {
                play()
            }
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun cancelOkLongPress() {
        okLongPressRunnable?.let { handler.removeCallbacks(it) }
        okLongPressRunnable = null
    }

    override fun onResume() {
        super.onResume()
        streamPlayer?.player?.play()
    }

    override fun onPause() {
        streamPlayer?.player?.pause()
        super.onPause()
    }

    override fun onDestroy() {
        cancelReconnect()
        cancelOkLongPress()
        hideChannelsRunnable?.let { handler.removeCallbacks(it) }
        hideHintRunnable?.let { handler.removeCallbacks(it) }
        streamPlayer?.release()
        streamPlayer = null
        super.onDestroy()
    }

    companion object {
        private const val MAX_REFRESH_FAILURES = 30
        private const val RECONNECT_MS = 2000L
        private const val CHANNELS_VISIBLE_MS = 5000L
        private const val HINT_VISIBLE_MS = 4000L
        private const val OK_LONG_PRESS_MS = 1500L
        private const val DEBUG_MAX_LINES = 25
    }
}
