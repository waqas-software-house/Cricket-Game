package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_career")
data class LocalCareerEntity(
    @PrimaryKey val userId: String,
    val displayName: String,
    val matchesPlayed: Long,
    val matchesWon: Long,
    val totalRuns: Long,
    val totalWickets: Long,
    val highScore: Long,
    val sixesHit: Long,
    val foursHit: Long,
    val xp: Long,
    val level: Long,
    val skillBatting: Long,
    val skillBowling: Long,
    val skillFielding: Long,
    val trophiesWon: Long
)

@Entity(tableName = "local_saved_matches")
data class LocalSavedMatchEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val format: String,
    val homeTeamName: String,
    val awayTeamName: String,
    val innings: Int,
    val runs: Int,
    val wickets: Int,
    val ballsBowled: Int,
    val targetScore: Int,
    val difficulty: String,
    val weather: String,
    val stadiumName: String,
    val completed: Boolean,
    val resultSummary: String,
    val updatedAtMs: Long
)

@Entity(tableName = "local_highlights")
data class LocalHighlightEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val matchTitle: String,
    val overBallLabel: String,
    val title: String,
    val commentary: String,
    val runsScored: Int,
    val isWicket: Boolean,
    val ballSpeedKph: Float,
    val keyframesSerialized: String,
    val timestampMs: Long
)

@Dao
interface LocalCricketDao {
    @Query("SELECT * FROM local_career WHERE userId = :userId LIMIT 1")
    fun observeCareer(userId: String): Flow<LocalCareerEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCareer(career: LocalCareerEntity)

    @Query("SELECT * FROM local_saved_matches WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeSavedMatches(userId: String): Flow<List<LocalSavedMatchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSavedMatch(match: LocalSavedMatchEntity)

    @Query("DELETE FROM local_saved_matches WHERE id = :matchId")
    suspend fun deleteSavedMatch(matchId: String)

    @Query("SELECT * FROM local_highlights WHERE userId = :userId ORDER BY timestampMs DESC LIMIT 30")
    fun observeHighlights(userId: String): Flow<List<LocalHighlightEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHighlight(highlight: LocalHighlightEntity)
}

@Database(
    entities = [LocalCareerEntity::class, LocalSavedMatchEntity::class, LocalHighlightEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ApexCricketDatabase : RoomDatabase() {
    abstract fun dao(): LocalCricketDao

    companion object {
        @Volatile
        private var INSTANCE: ApexCricketDatabase? = null

        fun getInstance(context: Context): ApexCricketDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ApexCricketDatabase::class.java,
                    "apex_cricket_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
