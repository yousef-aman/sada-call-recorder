package app.sada.ui.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale
import androidx.media3.common.AudioAttributes as PlayerAudioAttributes

object Speeds {
    private val cycle = listOf(1f, 1.5f, 2f)

    fun next(current: Float): Float {
        val index = cycle.indexOf(current)
        return if (index < 0) cycle.first() else cycle[(index + 1) % cycle.size]
    }

    fun label(speed: Float): String =
        if (speed % 1f == 0f) speed.toInt().toString() else String.format(Locale.US, "%.1f", speed)
}

enum class PlayerError {
    MISSING,
    UNPLAYABLE,
    // Another app's file while READ_MEDIA_AUDIO isn't granted; MediaStore would report it as missing
    NO_ACCESS,
    ;

    companion object {
        // Failing to open the file itself means it's missing; anything else means the file exists but can't be played
        fun ofOpenFailure(e: Exception): PlayerError = when (e) {
            is FileNotFoundException, is IllegalArgumentException -> MISSING
            else -> UNPLAYABLE
        }

        // The file can vanish between the open check and the player opening it
        fun ofPlaybackError(errorCode: Int): PlayerError =
            if (errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND) MISSING else UNPLAYABLE
    }
}

data class PlayerState(
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val mode: ListenMode = ListenMode.BOTH,
    val error: PlayerError? = null,
)

@OptIn(UnstableApi::class)
class PlayerController(context: Context) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = mutableState.asStateFlow()

    private var player: ExoPlayer? = null
    private var mixer: ChannelMixingAudioProcessor? = null
    private var prepared = false
    private var ticker: Job? = null
    private var resumeOnGain = false
    private var noisyRegistered = false

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val playerAttributes = PlayerAudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
        .build()

    // Speech is hard to hear when ducked, so pause instead of letting the system lower the volume
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener(::onFocusChange, Handler(Looper.getMainLooper()))
        .build()

    // Unplugging headphones moves audio to the speaker, and a recording is a private call
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) pause()
        }
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> if (!prepared) onPrepared()
                Player.STATE_ENDED -> onCompleted()
                Player.STATE_IDLE, Player.STATE_BUFFERING -> Unit
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "Playback error ${error.errorCodeName}", error)
            fail(PlayerError.ofPlaybackError(error.errorCode))
        }
    }

    fun load(uri: Uri) {
        release()
        if (!canOpen(uri)) return
        val channelMixer = ChannelMixingAudioProcessor()
        channelMixer.putChannelMixingMatrix(mutableState.value.mode.matrix())
        try {
            val exoPlayer = ExoPlayer.Builder(appContext, AudioOnlyRenderers(appContext, channelMixer), ContentOnlySource.factory(appContext))
                .setLooper(Looper.getMainLooper())
                .build()
            player = exoPlayer
            mixer = channelMixer
            registerNoisy()
            exoPlayer.setAudioAttributes(playerAttributes, false)
            exoPlayer.addListener(listener)
            exoPlayer.setPlaybackSpeed(mutableState.value.speed)
            exoPlayer.setMediaItem(MediaItem.fromUri(uri))
            exoPlayer.prepare()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Load failed", e)
            fail(PlayerError.UNPLAYABLE)
        }
    }

    fun showNoAccess() {
        release()
        mutableState.update { it.copy(error = PlayerError.NO_ACCESS) }
    }

    fun toggle() {
        val exoPlayer = player?.takeIf { prepared } ?: return
        if (exoPlayer.playWhenReady) {
            pause()
        } else {
            if (audioManager.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
            resumeOnGain = false
            start(exoPlayer)
        }
    }

    fun pause() {
        resumeOnGain = false
        pausePlayback()
        abandonFocus()
    }

    fun seekTo(ms: Long) {
        val exoPlayer = player?.takeIf { prepared } ?: return
        val target = ms.coerceIn(0, mutableState.value.durationMs)
        exoPlayer.seekTo(target)
        mutableState.update { it.copy(positionMs = target) }
    }

    fun cycleSpeed() {
        val speed = Speeds.next(mutableState.value.speed)
        mutableState.update { it.copy(speed = speed) }
        player?.setPlaybackSpeed(speed)
    }

    fun setMode(mode: ListenMode) {
        if (mutableState.value.mode == mode) return
        mutableState.update { it.copy(mode = mode) }
        val exoPlayer = player ?: return
        val channelMixer = mixer ?: return
        val matrix = mode.matrix()
        // The mixer runs on the playback thread, so the new matrix is handed over there
        exoPlayer.createMessage { _, _ ->
            channelMixer.putChannelMixingMatrix(matrix)
            Log.i(TAG, "Listen mode $mode applied")
        }.send()
        // Audio already decoded carries the old mix; seeking in place drops it
        if (prepared) exoPlayer.seekTo(exoPlayer.currentPosition)
    }

    fun release() {
        teardown()
        // Speed is a preference that carries across recordings; the listening side is per recording
        mutableState.value = PlayerState(speed = mutableState.value.speed)
    }

    private fun canOpen(uri: Uri): Boolean {
        val error = try {
            val descriptor = appContext.contentResolver.openAssetFileDescriptor(uri, "r")
            if (descriptor != null) {
                descriptor.close()
                return true
            }
            // null means the provider crashed, and the file may exist
            PlayerError.UNPLAYABLE
        } catch (e: IOException) {
            Log.w(TAG, "Open failed", e)
            PlayerError.ofOpenFailure(e)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Open failed", e)
            PlayerError.ofOpenFailure(e)
        }
        fail(error)
        return false
    }

    private fun onPrepared() {
        val exoPlayer = player ?: return
        prepared = true
        mutableState.update { it.copy(durationMs = exoPlayer.duration.coerceAtLeast(0)) }
    }

    private fun onCompleted() {
        stopTicker()
        abandonFocus()
        resumeOnGain = false
        player?.let {
            it.pause()
            it.seekTo(0)
        }
        mutableState.update { it.copy(playing = false, positionMs = 0) }
    }

    private fun onFocusChange(change: Int) {
        val exoPlayer = player?.takeIf { prepared } ?: return
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> if (resumeOnGain) {
                resumeOnGain = false
                start(exoPlayer)
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                if (exoPlayer.playWhenReady) {
                    resumeOnGain = true
                    pausePlayback()
                }
            AudioManager.AUDIOFOCUS_LOSS -> pause()
        }
    }

    private fun start(exoPlayer: ExoPlayer) {
        exoPlayer.play()
        mutableState.update { it.copy(playing = true) }
        startTicker()
    }

    private fun pausePlayback() {
        val exoPlayer = player ?: return
        stopTicker()
        if (prepared && exoPlayer.playWhenReady) exoPlayer.pause()
        mutableState.update { it.copy(playing = false, positionMs = currentPosition(exoPlayer)) }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val exoPlayer = player ?: break
                mutableState.update { it.copy(positionMs = currentPosition(exoPlayer)) }
                delay(TICK_MS)
            }
        }
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private fun currentPosition(exoPlayer: ExoPlayer): Long =
        exoPlayer.currentPosition.coerceIn(0, mutableState.value.durationMs)

    private fun fail(error: PlayerError) {
        teardown()
        mutableState.update { it.copy(playing = false, error = error) }
    }

    private fun teardown() {
        stopTicker()
        abandonFocus()
        unregisterNoisy()
        resumeOnGain = false
        player?.release()
        player = null
        mixer = null
        prepared = false
    }

    private fun registerNoisy() {
        if (noisyRegistered) return
        appContext.registerReceiver(
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            Context.RECEIVER_NOT_EXPORTED,
        )
        noisyRegistered = true
    }

    private fun unregisterNoisy() {
        if (!noisyRegistered) return
        appContext.unregisterReceiver(noisyReceiver)
        noisyRegistered = false
    }

    private fun abandonFocus() {
        audioManager.abandonAudioFocusRequest(focusRequest)
    }

    private companion object {
        const val TAG = "SadaPlayer"
        const val TICK_MS = 250L
    }
}
