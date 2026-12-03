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
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_places")
data class SavedPlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val address: String,
    val notes: String,
    val folderName: String,
    val typeName: String,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double?,
    val createdAt: Long
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_routes")
data class SavedRouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val originLabel: String,
    val destinationLabel: String,
    val originLat: Double,
    val originLng: Double,
    val destLat: Double,
    val destLng: Double,
    val travelModeName: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val geometryJson: String,
    val createdAt: Long,
    val pinnedQuickAccess: Boolean = false,
    val usageCount: Int = 0,
    val lastUsedAt: Long = 0L,
    val cloudDocId: String = ""
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val queryKey: String,
    val displayName: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long
)

@Entity(tableName = "custom_pins")
data class CustomPinEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val note: String,
    val latitude: Double,
    val longitude: Double,
    val colorHex: String,
    val createdAt: Long
)

@Entity(tableName = "offline_areas")
data class OfflineAreaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val layerName: String,
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double,
    val minZoom: Int,
    val maxZoom: Int,
    val tileCount: Int,
    val sizeBytes: Long,
    val createdAt: Long
)

@Entity(tableName = "cached_weather")
data class CachedWeatherEntity(
    @PrimaryKey val cacheKey: String,
    val locationLabel: String,
    val latitude: Double,
    val longitude: Double,
    val payloadJson: String,
    val updatedAt: Long
)

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SavedPlaceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SavedPlaceEntity): Long

    @Update
    suspend fun update(entity: SavedPlaceEntity)

    @Query("DELETE FROM saved_places WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM saved_places")
    suspend fun clearAll()
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name ASC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE name = :name")
    suspend fun delete(name: String)
}

@Dao
interface SavedRouteDao {
    @Query("SELECT * FROM saved_routes ORDER BY pinnedQuickAccess DESC, usageCount DESC, lastUsedAt DESC, createdAt DESC")
    fun observeAll(): Flow<List<SavedRouteEntity>>

    @Query("SELECT * FROM saved_routes ORDER BY pinnedQuickAccess DESC, usageCount DESC, lastUsedAt DESC, createdAt DESC")
    suspend fun getAllOnce(): List<SavedRouteEntity>

    @Query("SELECT * FROM saved_routes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SavedRouteEntity?

    @Query("SELECT * FROM saved_routes WHERE cloudDocId = :cloudDocId LIMIT 1")
    suspend fun getByCloudDocId(cloudDocId: String): SavedRouteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SavedRouteEntity): Long

    @Update
    suspend fun update(entity: SavedRouteEntity)

    @Query("DELETE FROM saved_routes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM saved_routes")
    suspend fun clearAll()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT 25")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE queryKey = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface CustomPinDao {
    @Query("SELECT * FROM custom_pins ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomPinEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: CustomPinEntity): Long

    @Update
    suspend fun update(entity: CustomPinEntity)

    @Query("DELETE FROM custom_pins WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM custom_pins")
    suspend fun clearAll()
}

@Dao
interface OfflineAreaDao {
    @Query("SELECT * FROM offline_areas ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<OfflineAreaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: OfflineAreaEntity): Long

    @Query("DELETE FROM offline_areas WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM offline_areas")
    suspend fun clearAll()
}

@Dao
interface CachedWeatherDao {
    @Query("SELECT * FROM cached_weather ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatest(): CachedWeatherEntity?

    @Query("SELECT * FROM cached_weather WHERE cacheKey = :key LIMIT 1")
    suspend fun getByKey(key: String): CachedWeatherEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedWeatherEntity)

    @Query("DELETE FROM cached_weather")
    suspend fun clearAll()
}

@Database(
    entities = [
        SavedPlaceEntity::class,
        FolderEntity::class,
        SavedRouteEntity::class,
        SearchHistoryEntity::class,
        CustomPinEntity::class,
        OfflineAreaEntity::class,
        CachedWeatherEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class TegasDatabase : RoomDatabase() {
    abstract fun savedPlaceDao(): SavedPlaceDao
    abstract fun folderDao(): FolderDao
    abstract fun savedRouteDao(): SavedRouteDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun customPinDao(): CustomPinDao
    abstract fun offlineAreaDao(): OfflineAreaDao
    abstract fun cachedWeatherDao(): CachedWeatherDao

    companion object {
        @Volatile
        private var INSTANCE: TegasDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saved_routes ADD COLUMN pinnedQuickAccess INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saved_routes ADD COLUMN usageCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saved_routes ADD COLUMN lastUsedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saved_routes ADD COLUMN cloudDocId TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE saved_routes SET lastUsedAt = createdAt WHERE lastUsedAt = 0")
            }
        }

        fun getInstance(context: Context): TegasDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TegasDatabase::class.java,
                    "tegas_map.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
