package com.andresp.aiultra.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "touch_profiles")
data class TouchProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val x: Int,
    val y: Int,
    val hint: String = "",
    val builtIn: Boolean = false,
)

@Entity(tableName = "aim_results")
data class AimResult(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val x: Int,
    val y: Int,
    val hits: Int,
    val total: Int,
    val avgError: Float,
    val avgMillis: Long,
    val createdAt: Long,
)

@Entity(tableName = "game_profiles")
data class GameProfile(
    @PrimaryKey val packageName: String,
    val label: String,
    val touchProfileId: Long,
    val openPanel: Boolean,
    val notes: String,
)

@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** "user", "assistant" (IA real) o "local" (guía fija sin IA). */
    val role: String,
    val text: String,
    val createdAt: Long,
)

@Entity(tableName = "creations")
data class Creation(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val prompt: String,
    val style: String,
    val size: String,
    val fileName: String,
    val createdAt: Long,
)

@Dao
interface TouchDao {
    @Query("SELECT * FROM touch_profiles ORDER BY id")
    fun profiles(): Flow<List<TouchProfile>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun seed(items: List<TouchProfile>)

    @Insert
    suspend fun insert(item: TouchProfile): Long

    @Update
    suspend fun update(item: TouchProfile)

    @Delete
    suspend fun delete(item: TouchProfile)

    @Insert
    suspend fun addResult(item: AimResult)

    @Query("SELECT * FROM aim_results ORDER BY createdAt DESC LIMIT 200")
    fun results(): Flow<List<AimResult>>

    @Query("DELETE FROM aim_results WHERE profileId = :profileId")
    suspend fun clearResults(profileId: Long)
}

@Dao
interface GameDao {
    @Query("SELECT * FROM game_profiles ORDER BY label")
    fun all(): Flow<List<GameProfile>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(item: GameProfile)

    @Delete
    suspend fun delete(item: GameProfile)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY id")
    fun all(): Flow<List<ChatMessage>>

    @Query("SELECT * FROM chat_messages WHERE role != 'local' ORDER BY id DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<ChatMessage>

    @Insert
    suspend fun insert(item: ChatMessage): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clear()
}

@Dao
interface CreationDao {
    @Query("SELECT * FROM creations ORDER BY id DESC")
    fun all(): Flow<List<Creation>>

    @Insert
    suspend fun insert(item: Creation): Long

    @Delete
    suspend fun delete(item: Creation)
}

@Database(
    entities = [TouchProfile::class, AimResult::class, GameProfile::class, ChatMessage::class, Creation::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun touch(): TouchDao
    abstract fun games(): GameDao
    abstract fun chat(): ChatDao
    abstract fun creations(): CreationDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "andres_ultra.db").build()
    }
}
