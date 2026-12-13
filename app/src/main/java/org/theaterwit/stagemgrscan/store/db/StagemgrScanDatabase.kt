package org.theaterwit.stagemgrscan.store.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The app's one database, in app-private storage. Excluded from backup and device
 * transfer (`res/xml/data_extraction_rules.xml`) because it holds patron names.
 * Schemas are exported to `app/schemas/`; a version bump needs a migration.
 *
 * Version 2 adds the nullable `door_list_meta.pretend_time` column. Room's auto-migration
 * from the exported version 1 schema adds it in place (`ALTER TABLE ... ADD COLUMN`), so
 * queued scans and the stored list survive the upgrade.
 */
@Database(
    entities = [DoorListMetaEntity::class, DoorListEntryEntity::class, ScanEntity::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class StagemgrScanDatabase : RoomDatabase() {
    abstract fun doorListDao(): DoorListDao

    abstract fun scanDao(): ScanDao

    companion object {
        const val FILE_NAME = "stagemgrscan.db"

        fun open(context: Context): StagemgrScanDatabase =
            Room.databaseBuilder(context.applicationContext, StagemgrScanDatabase::class.java, FILE_NAME).build()
    }
}
