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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.andresp.aiultra.domain.GameValues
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

/** Valores del juego guardados para un perfil. Si no hay fila, se calculan desde X/Y. */
@Entity(tableName = "game_sens")
data class GameSens(
    @PrimaryKey val profileId: Long,
    val general: Int,
    val redDot: Int,
    val scope2: Int,
    val scope4: Int,
    val sniper: Int,
) {
    val values: GameValues get() = GameValues(general, redDot, scope2, scope4, sniper)
}

/** Ancho mínimo de pantalla (dp) elegido para un perfil. */
@Entity(tableName = "profile_width")
data class ProfileWidth(@PrimaryKey val profileId: Long, val width: Int)

@Entity(tableName = "drag_scores")
data class DragScore(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val points: Int,
    val heads: Int,
    val createdAt: Long,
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

    @Query("SELECT * FROM game_sens")
    fun gameSens(): Flow<List<GameSens>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSens(item: GameSens)

    @Query("DELETE FROM game_sens WHERE profileId = :profileId")
    suspend fun clearSens(profileId: Long)

    @Query("SELECT * FROM profile_width")
    fun widths(): Flow<List<ProfileWidth>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveWidth(item: ProfileWidth)

    @Query("DELETE FROM profile_width WHERE profileId = :profileId")
    suspend fun clearWidth(profileId: Long)

    @Query("SELECT * FROM drag_scores ORDER BY createdAt DESC LIMIT 500")
    fun dragScores(): Flow<List<DragScore>>

    @Insert
    suspend fun addDragScore(item: DragScore)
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
    entities = [TouchProfile::class, AimResult::class, GameProfile::class, ChatMessage::class, Creation::class, GameSens::class, DragScore::class, ProfileWidth::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun touch(): TouchDao
    abstract fun games(): GameDao
    abstract fun chat(): ChatDao
    abstract fun creations(): CreationDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "andres_ultra.db").addMigrations(from1to2, from2to3).build()

        private val from2to3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `profile_width` (`profileId` INTEGER NOT NULL, `width` INTEGER NOT NULL, PRIMARY KEY(`profileId`))")
            }
        }

        /** Añade tablas sin tocar los datos de quien ya tenía la versión 1. */
        private val from1to2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `game_sens` (`profileId` INTEGER NOT NULL, `general` INTEGER NOT NULL, `redDot` INTEGER NOT NULL, " +
                        "`scope2` INTEGER NOT NULL, `scope4` INTEGER NOT NULL, `sniper` INTEGER NOT NULL, PRIMARY KEY(`profileId`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `drag_scores` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `profileId` INTEGER NOT NULL, " +
                        "`points` INTEGER NOT NULL, `heads` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
            }
        }
    }
}
