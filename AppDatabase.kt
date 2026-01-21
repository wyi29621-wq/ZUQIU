// data/database/AppDatabase.kt
package com.yourcompany.myapplication.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.yourcompany.myapplication.data.database.dao.*
import com.yourcompany.myapplication.data.database.entity.*

@Database(
    entities = [
        MatchEntity::class,
        TeamEntity::class,
        PredictionRuleEntity::class,
        TrainingDataEntity::class,
        ModelHistoryEntity::class,
        BetRecordEntity::class,
        LeagueEntity::class,
        PlayerEntity::class
    ],
    version = 10,
    exportSchema = true
)
@TypeConverters(
    MatchConverters::class,
    DateTimeConverters::class,
    JsonConverters::class,
    ListConverters::class,
    MapConverters::class
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun matchDao(): MatchDao
    abstract fun teamDao(): TeamDao
    abstract fun predictionRuleDao(): PredictionRuleDao
    abstract fun trainingDataDao(): TrainingDataDao
    abstract fun modelHistoryDao(): ModelHistoryDao
    abstract fun betRecordDao(): BetRecordDao
    abstract fun leagueDao(): LeagueDao
    abstract fun playerDao(): PlayerDao

    companion object {
        const val DATABASE_NAME = "football_predictor.db"
        private const val PREPOPULATE_DATA_VERSION = 10

        // 数据库迁移
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS `prediction_rules_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `condition_json` TEXT NOT NULL,
                        `action_json` TEXT NOT NULL,
                        `region` TEXT NOT NULL,
                        `priority` INTEGER NOT NULL DEFAULT 100,
                        `is_active` INTEGER NOT NULL DEFAULT 1,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        `last_used` INTEGER,
                        `success_rate` REAL DEFAULT 0.0,
                        `usage_count` INTEGER DEFAULT 0
                    )
                """)

                // 复制现有数据
                database.execSQL("""
                    INSERT INTO `prediction_rules_new` 
                    SELECT * FROM `prediction_rules`
                """)

                database.execSQL("DROP TABLE `prediction_rules`")
                database.execSQL("ALTER TABLE `prediction_rules_new` RENAME TO `prediction_rules`")

                // 创建索引
                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS `idx_prediction_rules_region_active` 
                    ON `prediction_rules`(`region`, `is_active`)
                """)
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 添加亚盘数据支持
                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `asian_handicap_data` TEXT
                """)

                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `prediction_metadata` TEXT
                """)
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 创建球队表
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS `teams` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `short_name` TEXT,
                        `country` TEXT NOT NULL,
                        `league` TEXT,
                        `elo_rating` REAL NOT NULL DEFAULT 1500.0,
                        `attack_strength` REAL DEFAULT 1.0,
                        `defense_strength` REAL DEFAULT 1.0,
                        `home_advantage` REAL DEFAULT 1.0,
                        `away_performance` REAL DEFAULT 1.0,
                        `form_last_5` TEXT DEFAULT '00000',
                        `form_last_10` TEXT DEFAULT '0000000000',
                        `goals_scored` INTEGER DEFAULT 0,
                        `goals_conceded` INTEGER DEFAULT 0,
                        `matches_played` INTEGER DEFAULT 0,
                        `wins` INTEGER DEFAULT 0,
                        `draws` INTEGER DEFAULT 0,
                        `losses` INTEGER DEFAULT 0,
                        `clean_sheets` INTEGER DEFAULT 0,
                        `failed_to_score` INTEGER DEFAULT 0,
                        `avg_possession` REAL DEFAULT 50.0,
                        `avg_shots` REAL DEFAULT 10.0,
                        `avg_shots_on_target` REAL DEFAULT 4.0,
                        `avg_corners` REAL DEFAULT 5.0,
                        `avg_fouls` REAL DEFAULT 12.0,
                        `avg_yellow_cards` REAL DEFAULT 2.0,
                        `avg_red_cards` REAL DEFAULT 0.1,
                        `home_record` TEXT,
                        `away_record` TEXT,
                        `last_updated` INTEGER NOT NULL,
                        `is_active` INTEGER NOT NULL DEFAULT 1,
                        `custom_data` TEXT
                    )
                """)

                database.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS `idx_teams_name_country` 
                    ON `teams`(`name`, `country`)
                """)
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 创建投注记录表
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS `bet_records` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `match_id` INTEGER NOT NULL,
                        `prediction_type` TEXT NOT NULL,
                        `prediction_value` TEXT NOT NULL,
                        `odds` REAL NOT NULL,
                        `stake` REAL NOT NULL,
                        `potential_return` REAL NOT NULL,
                        `actual_result` TEXT,
                        `profit_loss` REAL,
                        `status` TEXT NOT NULL DEFAULT 'pending',
                        `placed_at` INTEGER NOT NULL,
                        `settled_at` INTEGER,
                        `notes` TEXT,
                        FOREIGN KEY(`match_id`) REFERENCES `matches`(`id`) ON DELETE CASCADE
                    )
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS `idx_bet_records_match_id` 
                    ON `bet_records`(`match_id`)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS `idx_bet_records_status` 
                    ON `bet_records`(`status`)
                """)
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 添加比赛详情字段
                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `venue` TEXT
                """)

                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `attendance` INTEGER
                """)

                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `referee` TEXT
                """)

                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `weather` TEXT
                """)

                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `temperature` REAL
                """)

                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `pitch_condition` TEXT
                """)
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 创建联赛表
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS `leagues` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `country` TEXT NOT NULL,
                        `level` INTEGER NOT NULL DEFAULT 1,
                        `avg_goals` REAL NOT NULL DEFAULT 2.5,
                        `avg_home_goals` REAL NOT NULL DEFAULT 1.5,
                        `avg_away_goals` REAL NOT NULL DEFAULT 1.0,
                        `draw_rate` REAL NOT NULL DEFAULT 0.25,
                        `home_win_rate` REAL NOT NULL DEFAULT 0.45,
                        `away_win_rate` REAL NOT NULL DEFAULT 0.30,
                        `over_2_5_rate` REAL NOT NULL DEFAULT 0.50,
                        `btts_rate` REAL NOT NULL DEFAULT 0.50,
                        `clean_sheet_rate` REAL NOT NULL DEFAULT 0.30,
                        `red_card_rate` REAL NOT NULL DEFAULT 0.05,
                        `total_teams` INTEGER NOT NULL DEFAULT 20,
                        `season` TEXT NOT NULL,
                        `start_date` INTEGER NOT NULL,
                        `end_date` INTEGER NOT NULL,
                        `is_active` INTEGER NOT NULL DEFAULT 1,
                        `last_updated` INTEGER NOT NULL
                    )
                """)

                database.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS `idx_leagues_name_country_season` 
                    ON `leagues`(`name`, `country`, `season`)
                """)
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 创建球员表
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS `players` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `team_id` INTEGER NOT NULL,
                        `position` TEXT NOT NULL,
                        `jersey_number` INTEGER,
                        `nationality` TEXT,
                        `age` INTEGER,
                        `height` REAL,
                        `weight` REAL,
                        `market_value` REAL,
                        `goals` INTEGER DEFAULT 0,
                        `assists` INTEGER DEFAULT 0,
                        `yellow_cards` INTEGER DEFAULT 0,
                        `red_cards` INTEGER DEFAULT 0,
                        `minutes_played` INTEGER DEFAULT 0,
                        `rating` REAL DEFAULT 6.0,
                        `injury_status` TEXT DEFAULT 'fit',
                        `is_suspended` INTEGER DEFAULT 0,
                        `last_updated` INTEGER NOT NULL,
                        FOREIGN KEY(`team_id`) REFERENCES `teams`(`id`) ON DELETE CASCADE
                    )
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS `idx_players_team_id` 
                    ON `players`(`team_id`)
                """)
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 优化训练数据表
                database.execSQL("""
                    ALTER TABLE `training_data` 
                    ADD COLUMN `feature_vector` TEXT
                """)

                database.execSQL("""
                    ALTER TABLE `training_data` 
                    ADD COLUMN `prediction_accuracy` REAL DEFAULT 0.0
                """)

                database.execSQL("""
                    ALTER TABLE `training_data` 
                    ADD COLUMN `is_validated` INTEGER DEFAULT 0
                """)
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                // 添加实时数据支持
                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `live_data` TEXT
                """)

                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `odds_history` TEXT
                """)

                database.execSQL("""
                    ALTER TABLE `matches` 
                    ADD COLUMN `prediction_history` TEXT
                """)

                // 为实时数据创建索引
                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS `idx_matches_status_time` 
                    ON `matches`(`status`, `match_time`)
                """)
            }
        }

        fun getAllMigrations(): Array<Migration> = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10
        )

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context).also { instance = it }
            }
        }

        private fun buildDatabase(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME
            )
                .addMigrations(*getAllMigrations())
                .addCallback(DatabaseCallback(context))
                .setJournalMode(RoomDatabase.JournalMode.TRUNCATE)
                .enableMultiInstanceInvalidation()
                .setQueryExecutor { command ->
                    // 使用后台线程执行查询
                    kotlin.runCatching {
                        command.run()
                    }.onFailure {
                        Timber.e(it, "Database query failed")
                    }
                }
                .build()
        }
    }
}