package com.example.smartadblock.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BlockLogDao {
    @Insert suspend fun insert(log: BlockLog)
    @Query("SELECT * FROM block_logs ORDER BY timestamp DESC LIMIT 500") fun observeLatest(): Flow<List<BlockLog>>
    @Query("DELETE FROM block_logs") suspend fun clearAll()
}
