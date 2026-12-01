package app.sada.ui.player

import androidx.annotation.OptIn
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.UnstableApi

// The left channel is the owner, the right channel the other party
enum class ListenMode {
    BOTH,
    YOU,
    THEM,
    ;

    @OptIn(UnstableApi::class)
    fun matrix(): ChannelMixingMatrix {
        // Rows are input channels, columns output channels
        val coefficients = when (this) {
            // Phone speakers put the left channel in the quiet earpiece, so both sides go to both speakers
            BOTH -> floatArrayOf(1f, 1f, 1f, 1f)
            YOU -> floatArrayOf(1f, 1f, 0f, 0f)
            THEM -> floatArrayOf(0f, 0f, 1f, 1f)
        }
        return ChannelMixingMatrix(2, 2, coefficients)
    }
}
