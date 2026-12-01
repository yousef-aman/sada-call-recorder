package app.sada.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class Direction { INCOMING, OUTGOING, UNKNOWN }

enum class Status { RECORDING, DONE }

@Entity(tableName = "recordings")
data class Recording(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mediaUri: String,
    val fileName: String,
    val startedAt: Long,
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    val number: String? = null,
    val contactName: String? = null,
    val direction: Direction = Direction.UNKNOWN,
    val status: Status = Status.RECORDING,
    val youSpeechMs: Long? = null,
    val themSpeechMs: Long? = null,
    // False for a file another app or an earlier install made; opening it then needs READ_MEDIA_AUDIO
    @ColumnInfo(defaultValue = "1") val ownedByApp: Boolean = true,
)
