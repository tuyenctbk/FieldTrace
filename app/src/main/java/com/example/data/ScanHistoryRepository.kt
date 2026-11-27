package com.example.data

import kotlinx.coroutines.flow.Flow

class ScanHistoryRepository(private val scanHistoryDao: ScanHistoryDao) {

    val recentScans: Flow<List<ScanHistoryEntity>> = scanHistoryDao.getRecentScans()

    suspend fun saveScanResult(scan: ScanHistoryEntity): Long {
        return scanHistoryDao.insertAndTrimToLastTen(scan)
    }

    suspend fun deleteScanById(id: Int) {
        scanHistoryDao.deleteScanById(id)
    }

    suspend fun clearAllScans() {
        scanHistoryDao.clearAllScans()
    }
}
