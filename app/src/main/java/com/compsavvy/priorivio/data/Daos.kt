package com.compsavvy.priorivio.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE archived = 0 ORDER BY priority ASC, dueAt IS NULL, dueAt ASC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE status NOT IN ('COMPLETED','CANCELLED') AND dueAt IS NOT NULL")
    suspend fun openWithDue(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isPower3 = 1")
    suspend fun allPower3(): List<TaskEntity>

    @Upsert suspend fun upsert(task: TaskEntity)
    @Delete suspend fun delete(task: TaskEntity)
}

@Dao
interface PointDao {
    @Insert suspend fun insert(tx: PointTxEntity)

    @Query("SELECT COALESCE(SUM(points),0) FROM point_tx")
    fun observeTotal(): Flow<Int>

    @Query("SELECT COALESCE(SUM(points),0) FROM point_tx WHERE `key` = :key")
    suspend fun netForKey(key: String): Int

    @Query("SELECT * FROM point_tx ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<PointTxEntity>>
}

@Dao
interface FocusDao {
    @Insert suspend fun insert(s: FocusSessionEntity)

    @Query("SELECT * FROM focus_sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<FocusSessionEntity>>
}

@Database(
    entities = [TaskEntity::class, PointTxEntity::class, FocusSessionEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao
    abstract fun points(): PointDao
    abstract fun focus(): FocusDao
}
