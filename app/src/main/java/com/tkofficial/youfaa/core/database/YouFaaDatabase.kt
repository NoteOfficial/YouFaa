package com.tkofficial.youfaa.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        WatchHistoryEntity::class,
        WatchProgressEntity::class,
        WatchLaterEntity::class,
        LocalPlaylistEntity::class,
        LocalPlaylistItemEntity::class,
        LocalSubscriptionEntity::class,
        SearchHistoryEntity::class,
        DownloadEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class YouFaaDatabase : RoomDatabase() {
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun watchLaterDao(): WatchLaterDao
    abstract fun localPlaylistDao(): LocalPlaylistDao
    abstract fun localSubscriptionDao(): LocalSubscriptionDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloads` (
                        `downloadId` TEXT NOT NULL,
                        `videoId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `channelId` TEXT NOT NULL,
                        `channelName` TEXT NOT NULL,
                        `thumbnailUrl` TEXT,
                        `durationSeconds` INTEGER NOT NULL,
                        `streamUrl` TEXT NOT NULL,
                        `qualityLabel` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `fileExtension` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `isAudioOnly` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `bytesDownloaded` INTEGER NOT NULL,
                        `totalBytes` INTEGER NOT NULL,
                        `savedUriString` TEXT,
                        `tempFilePath` TEXT,
                        `errorMessage` TEXT,
                        `createdAtMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`downloadId`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `downloads` ADD COLUMN `userAgent` TEXT")
            }
        }

        fun build(context: Context): YouFaaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                YouFaaDatabase::class.java,
                "youfaa_local_library.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    }
}
