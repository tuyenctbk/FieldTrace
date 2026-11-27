package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ScanHistoryDao {

    @Query("SELECT * FROM scan_history ORDER BY timestamp DESC LIMIT 10")
    fun getRecentScans(): Flow<List<ScanHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScan(scan: ScanHistoryEntity): Long

    @Query(
        """
        DELETE FROM scan_history
        WHERE id NOT IN (
            SELECT id FROM scan_history ORDER BY timestamp DESC, id DESC LIMIT :limit
        )
        """
    )
    suspend fun pruneOldScans(limit: Int = MAX_SCAN_HISTORY)

    @Transaction
    suspend fun insertAndTrimToLastTen(scan: ScanHistoryEntity): Long {
        val insertedId = insertScan(scan)
        pruneOldScans(MAX_SCAN_HISTORY)
        return insertedId
    }

    @Query("DELETE FROM scan_history WHERE id = :id")
    suspend fun deleteScanById(id: Int)

    @Query("DELETE FROM scan_history")
    suspend fun clearAllScans()

    companion object {
        const val MAX_SCAN_HISTORY = 10
    }
}
