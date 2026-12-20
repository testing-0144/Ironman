package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        MemoryEntity::class,
        AiProviderEntity::class,
        AgentEntity::class,
        ExecutionLogEntity::class,
        AgentTaskEntity::class,
        AutonomousTaskRunEntity::class,
        OfflineAgentConfigEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class IronmanDatabase : RoomDatabase() {
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun providerDao(): ProviderDao
    abstract fun agentDao(): AgentDao
    abstract fun executionLogDao(): ExecutionLogDao
    abstract fun agentTaskDao(): AgentTaskDao
    abstract fun autonomousTaskHistoryDao(): AutonomousTaskHistoryDao
    abstract fun offlineAgentConfigDao(): OfflineAgentConfigDao

    companion object {
        @Volatile
        private var INSTANCE: IronmanDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE agents ADD COLUMN allowedTools TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE agents ADD COLUMN providerId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE agents ADD COLUMN temperature REAL NOT NULL DEFAULT 0.7")
                db.execSQL("ALTER TABLE agents ADD COLUMN maxTokens INTEGER NOT NULL DEFAULT 2048")
                db.execSQL("ALTER TABLE agents ADD COLUMN timeoutSeconds INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE agents ADD COLUMN maxRetries INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE agents ADD COLUMN streamingEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE agents ADD COLUMN attachedFiles TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE agents ADD COLUMN externalUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE agents ADD COLUMN githubUrl TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS autonomous_task_runs (
                        runId TEXT NOT NULL PRIMARY KEY,
                        goal TEXT NOT NULL,
                        orchestratorMode TEXT NOT NULL,
                        status TEXT NOT NULL,
                        planSummary TEXT NOT NULL,
                        synthesisOutput TEXT NOT NULL,
                        stepsTotal INTEGER NOT NULL,
                        stepsSucceeded INTEGER NOT NULL,
                        totalAttempts INTEGER NOT NULL,
                        durationMs INTEGER NOT NULL,
                        estimatedCostUsd REAL NOT NULL,
                        verified INTEGER NOT NULL,
                        errorMessage TEXT NOT NULL,
                        startedAt INTEGER NOT NULL,
                        completedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_autonomous_task_runs_startedAt ON autonomous_task_runs(startedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_autonomous_task_runs_status ON autonomous_task_runs(status)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_autonomous_task_runs_orchestratorMode ON autonomous_task_runs(orchestratorMode)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS offline_agent_configs (
                        configId TEXT NOT NULL PRIMARY KEY,
                        agentId TEXT NOT NULL,
                        agentName TEXT NOT NULL,
                        version INTEGER NOT NULL,
                        role TEXT NOT NULL,
                        description TEXT NOT NULL,
                        systemPrompt TEXT NOT NULL,
                        iconKey TEXT NOT NULL,
                        allowedToolsJson TEXT NOT NULL,
                        providerId TEXT NOT NULL,
                        temperature REAL NOT NULL,
                        maxTokens INTEGER NOT NULL,
                        timeoutSeconds INTEGER NOT NULL,
                        maxRetries INTEGER NOT NULL,
                        streamingEnabled INTEGER NOT NULL,
                        attachedFilesJson TEXT NOT NULL,
                        externalUrl TEXT NOT NULL,
                        githubUrl TEXT NOT NULL,
                        isPinnedOffline INTEGER NOT NULL,
                        cachedAt INTEGER NOT NULL,
                        checksumSha256 TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_offline_agent_configs_agentId ON offline_agent_configs(agentId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_offline_agent_configs_isPinnedOffline ON offline_agent_configs(isPinnedOffline)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_offline_agent_configs_cachedAt ON offline_agent_configs(cachedAt)")
            }
        }

        fun getInstance(context: Context): IronmanDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    IronmanDatabase::class.java,
                    "ironman_assistant.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
