package com.roamshield.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules")
    suspend fun getAll(): List<RuleEntity>

    @Insert
    suspend fun insert(rule: RuleEntity): Long

    @Insert
    suspend fun insertAll(rules: List<RuleEntity>)

    @Update
    suspend fun update(rule: RuleEntity)

    @Delete
    suspend fun delete(rule: RuleEntity)

    @Query("DELETE FROM rules")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(rules: List<RuleEntity>) {
        deleteAll()
        insertAll(rules)
    }
}

@Dao
interface CallDao {
    @Query("SELECT * FROM screened_calls ORDER BY time DESC LIMIT :limit")
    fun observeRecent(limit: Int = 500): Flow<List<ScreenedCallEntity>>

    @Query("SELECT * FROM screened_calls ORDER BY time DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<ScreenedCallEntity>

    @Insert
    suspend fun insert(call: ScreenedCallEntity): Long

    @Query("SELECT COUNT(*) FROM screened_calls WHERE number = :number AND time >= :since")
    suspend fun countNumberSince(number: String, since: Long): Int

    @Query("SELECT COUNT(*) FROM screened_calls WHERE series = :series AND time >= :since")
    suspend fun countSeriesSince(series: String, since: Long): Int

    @Query("SELECT COUNT(*) FROM screened_calls WHERE verdict IN ('REJECT', 'SILENCE') AND time >= :since")
    fun observeBlockedSince(since: Long): Flow<Int>

    @Query("SELECT callerName FROM screened_calls WHERE number = :number AND callerName IS NOT NULL AND callerName != '' ORDER BY time DESC LIMIT 1")
    suspend fun latestCallerName(number: String): String?

    @Query("SELECT * FROM screened_calls WHERE number = :number ORDER BY time DESC LIMIT 1")
    suspend fun lastCallFrom(number: String): ScreenedCallEntity?

    @Query("DELETE FROM screened_calls")
    suspend fun clear()

    @Query("DELETE FROM screened_calls WHERE time < :before")
    suspend fun deleteOlderThan(before: Long)
}

@Dao
interface FeedbackDao {
    @Insert
    suspend fun insert(feedback: FeedbackEntity): Long

    @Query("SELECT COUNT(*) FROM feedback WHERE number = :number AND label = :label")
    suspend fun countForNumber(number: String, label: String): Int

    @Query("SELECT COUNT(DISTINCT number) FROM feedback WHERE series = :series AND label = :label")
    suspend fun countForSeries(series: String, label: String): Int

    @Query("SELECT * FROM feedback")
    fun observeAll(): Flow<List<FeedbackEntity>>
}

@Dao
interface CommunityDao {
    @Query("SELECT * FROM community_entries")
    suspend fun getAll(): List<CommunityEntryEntity>

    @Query("SELECT COUNT(*) FROM community_entries")
    fun observeCount(): Flow<Int>

    @Insert
    suspend fun insertAll(entries: List<CommunityEntryEntity>)

    @Query("DELETE FROM community_entries")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(entries: List<CommunityEntryEntity>) {
        deleteAll()
        insertAll(entries)
    }
}
