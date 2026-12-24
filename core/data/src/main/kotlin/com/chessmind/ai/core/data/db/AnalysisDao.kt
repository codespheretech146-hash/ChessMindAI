package com.chessmind.ai.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AnalysisDao {
    @Query("SELECT * FROM analysis_history ORDER BY isPinned DESC, createdAtMs DESC")
    fun observeAll(): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analysis_history ORDER BY createdAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 5): Flow<List<AnalysisEntity>>

    @Query(
        """
        SELECT * FROM analysis_history
        WHERE fen LIKE '%' || :query || '%'
           OR COALESCE(bestMoveSan, '') LIKE '%' || :query || '%'
           OR tacticsJson LIKE '%' || :query || '%'
           OR threatsJson LIKE '%' || :query || '%'
           OR notes LIKE '%' || :query || '%'
        ORDER BY isPinned DESC, createdAtMs DESC
        """
    )
    fun search(query: String): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analysis_history WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AnalysisEntity?

    @Query("SELECT COUNT(*) FROM analysis_history")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AnalysisEntity): Long

    @Query("UPDATE analysis_history SET aiExplanation = :explanation WHERE id = :id")
    suspend fun updateAiExplanation(id: Long, explanation: String)

    @Query("UPDATE analysis_history SET notes = :notes WHERE id = :id")
    suspend fun updateNotes(id: Long, notes: String)

    @Query("UPDATE analysis_history SET isPinned = NOT isPinned WHERE id = :id")
    suspend fun togglePin(id: Long)

    @Query("DELETE FROM analysis_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM analysis_history")
    suspend fun deleteAll()
}
