package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface SufiAnalyticsDao {

    @Query("SELECT * FROM monthly_stats ORDER BY monthKey DESC")
    fun observeAllMonthlyStats(): Flow<List<MonthlyStatsEntity>>

    @Query("SELECT * FROM monthly_stats WHERE monthKey = :monthKey LIMIT 1")
    fun observeMonthlyStatsByKey(monthKey: String): Flow<MonthlyStatsEntity?>

    @Query("SELECT * FROM monthly_stats WHERE monthKey = :monthKey LIMIT 1")
    suspend fun getMonthlyStatsByKey(monthKey: String): MonthlyStatsEntity?

    @Query("SELECT COUNT(*) FROM monthly_stats")
    suspend fun getMonthlyStatsCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMonthlyStats(stats: MonthlyStatsEntity)

    @Query("SELECT * FROM diagnostic_logs ORDER BY timestamp DESC LIMIT 10")
    fun observeRecentDiagnosticLogs(): Flow<List<DiagnosticLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiagnosticLog(log: DiagnosticLogEntity)

    @Query("DELETE FROM diagnostic_logs WHERE id NOT IN (SELECT id FROM diagnostic_logs ORDER BY timestamp DESC LIMIT 50)")
    suspend fun pruneOldDiagnosticLogs()

    @Query("DELETE FROM diagnostic_logs")
    suspend fun clearAllDiagnosticLogs()
}

@Database(
    entities = [MonthlyStatsEntity::class, DiagnosticLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SufiDatabase : RoomDatabase() {
    abstract fun analyticsDao(): SufiAnalyticsDao

    companion object {
        @Volatile
        private var INSTANCE: SufiDatabase? = null

        fun getInstance(context: Context): SufiDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    SufiDatabase::class.java,
                    "sufi_assist_offline.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
