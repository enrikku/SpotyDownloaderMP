package com.enrikku.spotydownloadermp.data.queue

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

/** Una canción de la cola. La pista va serializada en JSON: solo se lee y escribe entera. */
@Entity(tableName = "queue_items")
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackJson: String,
    val format: String,
    val status: String,
    val error: String? = null,
)

/** Una selección (álbumes, playlists o canciones) pendiente de convertir en canciones. */
@Entity(tableName = "pending_requests")
data class PendingRequestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val requestJson: String,
    val format: String,
)

@Dao
interface QueueDao {
    @Query("SELECT * FROM queue_items ORDER BY id")
    suspend fun items(): List<QueueItemEntity>

    @Insert
    suspend fun insertItems(items: List<QueueItemEntity>): List<Long>

    @Query("UPDATE queue_items SET status = :status, error = :error WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, error: String?)

    @Query("UPDATE queue_items SET status = :status, error = NULL WHERE id IN (:ids)")
    suspend fun updateStatuses(ids: List<Long>, status: String)

    @Query("DELETE FROM queue_items")
    suspend fun clearItems()

    @Query("SELECT * FROM pending_requests ORDER BY id LIMIT 1")
    suspend fun firstRequest(): PendingRequestEntity?

    @Query("SELECT COUNT(*) FROM pending_requests")
    suspend fun requestCount(): Int

    @Insert
    suspend fun insertRequest(request: PendingRequestEntity): Long

    @Query("DELETE FROM pending_requests WHERE id = :id")
    suspend fun deleteRequest(id: Long)

    @Query("DELETE FROM pending_requests")
    suspend fun clearRequests()
}

@Database(entities = [QueueItemEntity::class, PendingRequestEntity::class], version = 1, exportSchema = false)
abstract class QueueDatabase : RoomDatabase() {
    abstract fun queueDao(): QueueDao
}
