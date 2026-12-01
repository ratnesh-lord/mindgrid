package com.mindgrid.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(tableName = "skeleton")
data class SkeletonEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Dao
interface SkeletonDao {
    @Insert
    suspend fun insert(entity: SkeletonEntity): Long

    @Query("SELECT COUNT(*) FROM skeleton")
    suspend fun count(): Int
}

@Database(entities = [SkeletonEntity::class], version = 1, exportSchema = true)
abstract class SkeletonDatabase : RoomDatabase() {
    abstract fun dao(): SkeletonDao

    companion object {
        fun create(context: Context): SkeletonDatabase =
            Room.databaseBuilder(context, SkeletonDatabase::class.java, "skeleton.db").build()
    }
}
