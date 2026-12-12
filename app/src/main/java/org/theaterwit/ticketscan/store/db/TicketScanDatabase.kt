package org.theaterwit.ticketscan.store.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The app's one database, in app-private storage. Excluded from backup and device
 * transfer (`res/xml/data_extraction_rules.xml`) because it holds patron names.
 * Schemas are exported to `app/schemas/`; a version bump needs a migration.
 */
@Database(
    entities = [DoorListMetaEntity::class, DoorListEntryEntity::class, ScanEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class TicketScanDatabase : RoomDatabase() {
    abstract fun doorListDao(): DoorListDao

    abstract fun scanDao(): ScanDao

    companion object {
        const val FILE_NAME = "ticketscan.db"

        fun open(context: Context): TicketScanDatabase =
            Room.databaseBuilder(context.applicationContext, TicketScanDatabase::class.java, FILE_NAME).build()
    }
}
