package app.overandout.radio.data.repository

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/** One transmission, reception or alert. Never contains audio. */
@Entity(tableName = "session_log")
data class SessionLogRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val direction: String,
    val channel: Int,
    val durationMs: Long,
    val srcId: String,
    val callsign: String,
    val lossPercent: Double,
    val timestampMs: Long,
)

@Dao
interface SessionLogDao {
    @Query("SELECT * FROM (SELECT * FROM session_log ORDER BY timestampMs DESC, id DESC LIMIT :limit) ORDER BY timestampMs, id")
    suspend fun latest(limit: Int): List<SessionLogRow>

    @Insert
    suspend fun insert(row: SessionLogRow)

    @Query("DELETE FROM session_log")
    suspend fun clear()

    @Query("DELETE FROM session_log WHERE timestampMs < :beforeMs")
    suspend fun deleteOlderThan(beforeMs: Long)
}

@Database(entities = [SessionLogRow::class], version = 1, exportSchema = false)
abstract class SessionLogDatabase : RoomDatabase() {
    abstract fun dao(): SessionLogDao

    companion object {
        @Volatile private var instance: SessionLogDatabase? = null

        /** Each test has its own storage folder. */
        @VisibleForTesting
        internal fun closeForTest() {
            instance?.close()
            instance = null
        }

        fun get(context: Context): SessionLogDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(context.applicationContext, SessionLogDatabase::class.java, "session_log.db")
                    .build()
                    .also { instance = it }
            }
    }
}
