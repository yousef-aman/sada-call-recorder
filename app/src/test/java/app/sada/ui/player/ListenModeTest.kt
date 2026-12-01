package app.sada.ui.player

import androidx.media3.common.audio.ChannelMixingMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ListenModeTest {
    private fun gain(mode: ListenMode, input: Int, output: Int) = mode.matrix().getMixingCoefficient(input, output)

    // Phone speakers split stereo between the quiet earpiece and the loud bottom speaker, so each side goes to both
    @Test
    fun bothPlaysEachSideInBothSpeakers() {
        for (input in listOf(LEFT, RIGHT)) {
            for (output in listOf(LEFT, RIGHT)) {
                assertEquals(1f, gain(ListenMode.BOTH, input, output), 0f)
            }
        }
    }

    @Test
    fun bothStaysActiveSoLaterModeChangesApplyWithoutReconfiguring() {
        assertFalse(ListenMode.BOTH.matrix().isIdentity)
    }

    @Test
    fun youPlaysTheLeftChannelInBothEars() {
        assertEquals(1f, gain(ListenMode.YOU, LEFT, LEFT), 0f)
        assertEquals(1f, gain(ListenMode.YOU, LEFT, RIGHT), 0f)
        assertEquals(0f, gain(ListenMode.YOU, RIGHT, LEFT), 0f)
        assertEquals(0f, gain(ListenMode.YOU, RIGHT, RIGHT), 0f)
    }

    @Test
    fun themPlaysTheRightChannelInBothEars() {
        assertEquals(0f, gain(ListenMode.THEM, LEFT, LEFT), 0f)
        assertEquals(0f, gain(ListenMode.THEM, LEFT, RIGHT), 0f)
        assertEquals(1f, gain(ListenMode.THEM, RIGHT, LEFT), 0f)
        assertEquals(1f, gain(ListenMode.THEM, RIGHT, RIGHT), 0f)
    }

    @Test
    fun everyModeIsStereoToStereo() {
        for (mode in ListenMode.entries) {
            val matrix: ChannelMixingMatrix = mode.matrix()
            assertEquals(2, matrix.inputChannelCount)
            assertEquals(2, matrix.outputChannelCount)
        }
    }

    private companion object {
        const val LEFT = 0
        const val RIGHT = 1
    }
}
