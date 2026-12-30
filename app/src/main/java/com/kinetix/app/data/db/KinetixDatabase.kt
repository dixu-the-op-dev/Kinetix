package com.kinetix.app.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "agent_runs")
data class AgentRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val command: String,
    val appLabel: String,
    val provider: String,
    val model: String,
    val status: String, // Success, Stopped, Failed
    val stepCount: Int,
    val durationMs: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "agent_steps",
    foreignKeys = [
        ForeignKey(
            entity = AgentRunEntity::class,
            parentColumns = ["id"],
            childColumns = ["runId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("runId")]
)
data class AgentStepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val runId: Long,
    val stepIndex: Int,
    val action: String,
    val description: String,
    val succeeded: Boolean
)

data class AgentRunWithSteps(
    @Embedded val run: AgentRunEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "runId"
    )
    val steps: List<AgentStepEntity>
)

@Dao
interface HistoryDao {
    @Transaction
    @Query("SELECT * FROM agent_runs ORDER BY createdAt DESC LIMIT 100")
    fun observeRunsWithSteps(): Flow<List<AgentRunWithSteps>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRun(run: AgentRunEntity): Long

    @Query("UPDATE agent_runs SET status = :status, stepCount = :stepCount, durationMs = :durationMs, appLabel = :appLabel WHERE id = :runId")
    suspend fun finishRun(runId: Long, status: String, stepCount: Int, durationMs: Long, appLabel: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStep(step: AgentStepEntity)

    @Query("DELETE FROM agent_runs")
    suspend fun clearAll()
}

@Database(
    entities = [AgentRunEntity::class, AgentStepEntity::class],
    version = 1,
    exportSchema = false
)
abstract class KinetixDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao

    companion object {
        @Volatile
        private var instance: KinetixDatabase? = null

        fun getInstance(context: Context): KinetixDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KinetixDatabase::class.java,
                    "kinetix_history.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}
