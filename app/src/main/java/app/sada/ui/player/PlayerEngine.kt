package app.sada.ui.player

import android.content.Context
import android.os.Handler
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.metadata.MetadataOutput
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.text.SubtitleParser
import app.sada.BuildConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.log10

// Recordings are local AAC in MP4 with no video or text, so only those parts of the player are built
@OptIn(UnstableApi::class)
internal class AudioOnlyRenderers(
    private val context: Context,
    private val mixer: AudioProcessor,
) : RenderersFactory {
    override fun createRenderers(
        eventHandler: Handler,
        videoRendererEventListener: VideoRendererEventListener,
        audioRendererEventListener: AudioRendererEventListener,
        textRendererOutput: TextOutput,
        metadataRendererOutput: MetadataOutput,
    ): Array<Renderer> {
        val processors = if (BuildConfig.DEBUG) arrayOf(mixer, OutputLevelProbe()) else arrayOf(mixer)
        val sink = DefaultAudioSink.Builder(context).setAudioProcessors(processors).build()
        return arrayOf(
            MediaCodecAudioRenderer(context, MediaCodecSelector.DEFAULT, eventHandler, audioRendererEventListener, sink),
        )
    }
}

@OptIn(UnstableApi::class)
internal object ContentOnlySource {
    fun factory(context: Context): MediaSource.Factory {
        val appContext = context.applicationContext
        return ProgressiveMediaSource.Factory(
            DataSource.Factory { ContentDataSource(appContext) },
            ExtractorsFactory { arrayOf(Mp4Extractor(SubtitleParser.Factory.UNSUPPORTED)) },
        )
    }
}

// Debug builds log what each ear actually receives once per second of audio
@OptIn(UnstableApi::class)
private class OutputLevelProbe : BaseAudioProcessor() {
    private var sumLeft = 0.0
    private var sumRight = 0.0
    private var frames = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2) {
            inputAudioFormat
        } else {
            AudioProcessor.AudioFormat.NOT_SET
        }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // The pipeline also queues the shared empty buffer, which is this processor's initial output buffer too
        if (!inputBuffer.hasRemaining()) return
        val samples = inputBuffer.duplicate().order(ByteOrder.nativeOrder())
        while (samples.remaining() >= FRAME_BYTES) {
            val left = samples.short / FULL_SCALE
            val right = samples.short / FULL_SCALE
            sumLeft += left * left
            sumRight += right * right
            if (++frames == inputAudioFormat.sampleRate) report()
        }
        val output = replaceOutputBuffer(inputBuffer.remaining())
        output.put(inputBuffer)
        output.flip()
    }

    override fun onReset() = clear()

    private fun report() {
        Log.d(TAG, String.format(Locale.US, "Output level L=%.1f R=%.1f dBFS", db(sumLeft), db(sumRight)))
        clear()
    }

    private fun clear() {
        sumLeft = 0.0
        sumRight = 0.0
        frames = 0
    }

    private fun db(sum: Double): Double = if (sum <= 0) SILENT_DB else 10 * log10(sum / frames)

    private companion object {
        const val TAG = "SadaPlayerLevels"
        const val FRAME_BYTES = 4
        const val FULL_SCALE = 32768.0
        const val SILENT_DB = -120.0
    }
}
