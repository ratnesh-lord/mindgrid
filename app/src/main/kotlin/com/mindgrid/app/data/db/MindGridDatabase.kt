package com.mindgrid.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        GameRecordEntity::class,
        ModeProgressEntity::class,
        SavedGameEntity::class,
        AchievementEntity::class,
        SeenPuzzleEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class MindGridDatabase : RoomDatabase() {
    abstract fun records(): GameRecordDao
    abstract fun progress(): ModeProgressDao
    abstract fun saves(): SavedGameDao
    abstract fun achievements(): AchievementDao
    abstract fun seen(): SeenPuzzleDao

    companion object {
        fun create(context: Context): MindGridDatabase =
            Room.databaseBuilder(context.applicationContext, MindGridDatabase::class.java, "mindgrid.db").build()

        fun inMemory(context: Context): MindGridDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, MindGridDatabase::class.java).allowMainThreadQueries().build()
    }
}
