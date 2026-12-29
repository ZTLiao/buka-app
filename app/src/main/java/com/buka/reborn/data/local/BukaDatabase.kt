package com.buka.reborn.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val key: String,           // "comic:<pathWord>" / "novel:<pathWord>"
    val kind: String,                      // comic / novel
    val pathWord: String,
    val uuid: String,
    val title: String,
    val cover: String,
    val author: String,
    val lastChapter: String = "",          // 作品最新一话 / 最新一卷
    val lastChapterUuid: String = "",      // 作品最新章节 uuid（用于判断是否有更新）
    val updateAt: Long = 0L,               // 作品更新时间（远端），0 = 未知
    val addedAt: Long = 0L,                // 收藏时间
    val updatedAt: Long = 0L,              // 本地记录最后写入时间
    val groupName: String = "",            // 书架分组名，空串 = 未分组
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val key: String,           // "comic:<pathWord>" / "novel:<pathWord>"
    val kind: String,
    val pathWord: String,
    val title: String,
    val cover: String,
    val chapterUuid: String,
    val chapterName: String,
    val page: Int,
    val updatedAt: Long,
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val chapterUuid: String,
    val pathWord: String,
    val kind: String,
    val title: String,
    val chapterName: String,
    val filePath: String,
    val total: Int,
    val downloaded: Int,
    val status: String,                    // waiting / downloading / complete / failed
    val updatedAt: Long,
)

@Dao
interface BukaDao {
    @Query("SELECT * FROM favorites ORDER BY updatedAt DESC")
    fun favorites(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites WHERE kind = :kind ORDER BY updatedAt DESC")
    fun favoritesByKind(kind: String): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites WHERE key = :key LIMIT 1")
    suspend fun favorite(key: String): FavoriteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE key = :key")
    suspend fun deleteFavorite(key: String)

    /** 批量移动收藏到指定分组（group = "" 表示移出分组） */
    @Query("UPDATE favorites SET groupName = :group WHERE key IN (:keys)")
    suspend fun moveFavorites(keys: List<String>, group: String)

    @Query("SELECT * FROM history ORDER BY updatedAt DESC")
    fun history(): Flow<List<HistoryEntity>>

    @Query("SELECT * FROM history WHERE key = :key LIMIT 1")
    suspend fun historyItem(key: String): HistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entity: HistoryEntity)

    @Query("DELETE FROM history WHERE key = :key")
    suspend fun deleteHistory(key: String)

    @Query("SELECT * FROM downloads ORDER BY updatedAt DESC")
    fun downloads(): Flow<List<DownloadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(entity: DownloadEntity)

    @Query("DELETE FROM downloads WHERE chapterUuid = :chapterUuid")
    suspend fun deleteDownload(chapterUuid: String)

    @Query("SELECT * FROM downloads WHERE chapterUuid = :chapterUuid LIMIT 1")
    suspend fun downloadByUuid(chapterUuid: String): DownloadEntity?
}

@Database(
    entities = [FavoriteEntity::class, HistoryEntity::class, DownloadEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class BukaDatabase : RoomDatabase() {
    abstract fun dao(): BukaDao

    companion object {
        /** v1 → v2：收藏增加最新话 / 更新时间 / 收藏时间字段，旧数据的收藏时间回填为原 updatedAt */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE favorites ADD COLUMN lastChapter TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE favorites ADD COLUMN lastChapterUuid TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE favorites ADD COLUMN updateAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE favorites ADD COLUMN addedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE favorites SET addedAt = updatedAt WHERE addedAt = 0")
            }
        }

        /** v2 → v3：收藏增加书架分组字段，旧数据默认未分组 */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE favorites ADD COLUMN groupName TEXT NOT NULL DEFAULT ''")
            }
        }
    }
}
