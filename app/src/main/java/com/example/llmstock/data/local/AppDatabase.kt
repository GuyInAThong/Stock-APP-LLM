package com.example.llmstock.data.local

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.llmstock.data.model.Item
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {
    @Query("SELECT * FROM items WHERE deleted = 0 ORDER BY name ASC")
    fun getAllItems(): Flow<List<Item>>

    @Query("SELECT * FROM items")
    suspend fun getAllItemsSync(): List<Item>

    @Query("SELECT * FROM items WHERE id = :id AND deleted = 0")
    suspend fun getItemById(id: String): Item?

    @Query("SELECT * FROM items WHERE barcode = :barcode AND deleted = 0 LIMIT 1")
    suspend fun getItemByBarcode(barcode: String): Item?

    @Query("SELECT * FROM items WHERE location = :location AND deleted = 0 ORDER BY name ASC")
    fun getItemsByLocation(location: String): Flow<List<Item>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: Item)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<Item>)

    @Update
    suspend fun updateItem(item: Item)

    /** Soft delete: the row stays so the deletion can be synced. */
    @Query("UPDATE items SET deleted = 1, lastUpdated = :now WHERE id = :id")
    suspend fun deleteItemById(id: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM items WHERE id IN (:ids)")
    suspend fun purgeItems(ids: List<String>)

    /** Picture bookkeeping only, so lastUpdated stays. No-op if the picture changed meanwhile. */
    @Query("UPDATE items SET imageKey = :key WHERE id = :id AND imageUrl IS :imageUrl")
    suspend fun setImageKey(id: String, imageUrl: String?, key: String)

    @Query("UPDATE items SET imageUrl = :path WHERE id = :id AND imageKey = :key")
    suspend fun setImagePath(id: String, key: String, path: String)

    @Query("SELECT * FROM items WHERE quantity <= minQuantity AND autoRestock = 1 AND deleted = 0 ORDER BY name ASC")
    fun getOutOfStockItems(): Flow<List<Item>>
}

@Database(entities = [Item::class, LocationEntity::class, SubLocationEntity::class, SyncBaseline::class], version = 11, exportSchema = true)
@TypeConverters(StoreListConverter::class, BatchListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun locationDao(): LocationDao
    abstract fun syncBaselineDao(): SyncBaselineDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN stores TEXT")
                db.execSQL("ALTER TABLE items ADD COLUMN onlineImageUrl TEXT")
            }
        }

        /** Adds the per-expiry batches (JSON). Existing rows get NULL, meaning "no batches, all stock untracked". */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN batches TEXT")
            }
        }

        /** Adds the per-item freshness period. Existing rows get NULL, meaning "use the category default". */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN freshDays INTEGER")
            }
        }

        /** Adds the exact spot inside a location. Existing rows get NULL, meaning "not set". */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN subLocation TEXT")
            }
        }

        /** Adds the per-item warning window. Existing rows get NULL, meaning "use the global setting". */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN warnDays INTEGER")
            }
        }

        /** Adds indexes on freshDays and warnDays for faster queries; supports OCR auto-fill lookups. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_items_freshDays ON items(freshDays)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_items_warnDays ON items(warnDays)")
            }
        }

        /**
         * Replaces the hard-coded Fridge/Freezer/Pantry/Office enum with user-editable rooms. Creates the
         * two new empty tables only; existing items keep whatever string they had in `location`/`subLocation`
         * (e.g. "FRIDGE", "fridge_shelf_1"). Those no longer match any row, so such items show as unassigned
         * until the user re-files them or imports a locations text file with matching names and reassigns.
         * This is intentional: a fresh install starts with zero rooms, and old data is never deleted.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `locations` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sub_locations` (" +
                        "`id` TEXT NOT NULL, `locationId` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`locationId`) REFERENCES `locations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sub_locations_locationId ON sub_locations(locationId)")
            }
        }

        /** Sync bookkeeping for rooms and spots. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("locations", "sub_locations")) {
                    db.execSQL("ALTER TABLE $table ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE $table ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE $table ADD COLUMN replacedBy TEXT")
                }
            }
        }

        /**
         * Soft-deleted items, cloud picture names and the last-synced copy of each item. Also drops the two
         * indexes from 6->7, which the entity never declared.
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN deleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE items ADD COLUMN imageKey TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `sync_baseline` (`itemId` TEXT NOT NULL, `json` TEXT, " +
                        "`pendingJson` TEXT, PRIMARY KEY(`itemId`))"
                )
                db.execSQL("DROP INDEX IF EXISTS idx_items_freshDays")
                db.execSQL("DROP INDEX IF EXISTS idx_items_warnDays")
            }
        }

        /**
         * Per-item grocery-list control: existing rows default to 1 (auto-restock on), which preserves
         * the behaviour every item had before this column existed.
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN autoRestock INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun getDatabase(context: android.content.Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "item_database"
                )
                    .addMigrations(
                        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
                        MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                        MIGRATION_9_10, MIGRATION_10_11
                    )
                    .build().also { INSTANCE = it }
            }
        }
    }
}
