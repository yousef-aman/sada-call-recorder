package app.sada.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings WHERE status = 'DONE' ORDER BY startedAt DESC, id DESC")
    fun observeDone(): Flow<List<Recording>>

    @Insert
    suspend fun insert(recording: Recording): Long

    @Insert
    suspend fun insertAll(recordings: List<Recording>)

    @Update
    suspend fun update(recording: Recording)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun byId(id: Long): Recording?

    @Query("SELECT * FROM recordings WHERE status = :status")
    suspend fun byStatus(status: Status): List<Recording>

    @Query("SELECT * FROM recordings")
    suspend fun all(): List<Recording>

    @Query("SELECT id FROM recordings")
    suspend fun ids(): List<Long>

    @Query("UPDATE recordings SET youSpeechMs = :youMs, themSpeechMs = :themMs WHERE id = :id")
    suspend fun setSpeech(id: Long, youMs: Long, themMs: Long)

    @Query(
        "SELECT * FROM recordings WHERE status = 'DONE' AND (youSpeechMs IS NULL OR themSpeechMs IS NULL) " +
            "ORDER BY startedAt DESC LIMIT :limit",
    )
    suspend fun missingSpeech(limit: Int): List<Recording>

    @Query(
        "SELECT * FROM recordings WHERE status = 'DONE' AND youSpeechMs IS NOT NULL AND themSpeechMs IS NOT NULL " +
            "ORDER BY startedAt DESC",
    )
    suspend fun withSpeech(): List<Recording>
}
