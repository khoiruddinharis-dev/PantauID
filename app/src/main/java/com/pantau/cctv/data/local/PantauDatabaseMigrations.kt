package com.pantau.cctv.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Deterministic SQLite schema migrations for [PantauDatabase].
 * Never uses destructive fallbacks so favorites, watch history, routes, and manual cameras persist.
 */
object PantauDatabaseMigrations {

    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE cameras ADD COLUMN category TEXT NOT NULL DEFAULT 'STREET'")
            db.execSQL("ALTER TABLE cameras ADD COLUMN tollRoadName TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE cameras ADD COLUMN kmMarker REAL DEFAULT NULL")
            db.execSQL("ALTER TABLE cameras ADD COLUMN searchAliases TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE cameras ADD COLUMN sourcePortal TEXT NOT NULL DEFAULT ''")

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cameras_province` ON `cameras` (`province`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cameras_category` ON `cameras` (`category`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_cameras_tollRoadName` ON `cameras` (`tollRoadName`)")
        }
    }
}
