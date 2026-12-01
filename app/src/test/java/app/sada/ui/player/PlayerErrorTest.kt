package app.sada.ui.player

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException

class PlayerErrorTest {
    @Test
    fun fileThatCannotBeOpenedIsMissing() {
        assertEquals(PlayerError.MISSING, PlayerError.ofOpenFailure(FileNotFoundException("No item at content://media/1")))
    }

    @Test
    fun unparseableUriIsMissing() {
        assertEquals(PlayerError.MISSING, PlayerError.ofOpenFailure(IllegalArgumentException("Unknown URI")))
    }

    @Test
    fun deniedAccessToExistingFileIsUnplayable() {
        assertEquals(PlayerError.UNPLAYABLE, PlayerError.ofOpenFailure(SecurityException("Permission denied")))
    }

    @Test
    fun otherIoFailureIsUnplayable() {
        assertEquals(PlayerError.UNPLAYABLE, PlayerError.ofOpenFailure(IOException("read failed")))
    }

    @Test
    fun fileGoneWhenThePlayerOpensItIsMissing() {
        assertEquals(PlayerError.MISSING, PlayerError.ofPlaybackError(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND))
    }

    @Test
    fun decoderOrFormatFailureIsUnplayable() {
        assertEquals(PlayerError.UNPLAYABLE, PlayerError.ofPlaybackError(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED))
        assertEquals(PlayerError.UNPLAYABLE, PlayerError.ofPlaybackError(PlaybackException.ERROR_CODE_DECODING_FAILED))
        assertEquals(PlayerError.UNPLAYABLE, PlayerError.ofPlaybackError(PlaybackException.ERROR_CODE_IO_NO_PERMISSION))
        assertEquals(PlayerError.UNPLAYABLE, PlayerError.ofPlaybackError(PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED))
    }
}
