package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Primary Room database backing indexed workspace & storage files, Vault entries, tags,
 * custom virtual/linked folders, SAF mounted roots, cloud mounts, and LAN/cloud transfer logs.
 */
@Database(
    entities = [
        IndexedFileEntity::class,
        TagEntity::class,
        FileTagCrossRef::class,
        CustomFolderEntity::class,
        CustomFolderItemCrossRef::class,
        MountedRootEntity::class,
        CloudConnectionEntity::class,
        TransferRecordEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AetherDatabase : RoomDatabase() {
    abstract fun aetherDao(): AetherDao

    companion object {
        @Volatile
        private var INSTANCE: AetherDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN encryptBeforeUpload INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE cloud_connections ADD COLUMN encryptedCloudPassphrase TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_indexed_files_isEncrypted_isHiddenOrTemp_lastModified ON indexed_files(isEncrypted, isHiddenOrTemp, lastModified)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_indexed_files_sourceType_sourceId ON indexed_files(sourceType, sourceId)"
                )
            }
        }

        fun getInstance(context: Context): AetherDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AetherDatabase::class.java,
                    "aether_files_encrypted_meta.db"
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
