package com.apexapps.safepath

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

// Member A: one trusted contact, stored locally on this phone only (Room table trusted_contacts).
@Entity(tableName = "trusted_contacts")
data class TrustedContact(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nickname: String,
    val phone: String,
)

// Member A: CRUD operations for trusted contacts.
@Dao
interface TrustedContactDao {
    @Query("SELECT * FROM trusted_contacts ORDER BY nickname COLLATE NOCASE, id")
    fun observeAll(): Flow<List<TrustedContact>>

    @Query("SELECT * FROM trusted_contacts WHERE phone = :phone LIMIT 1")
    suspend fun findByPhone(phone: String): TrustedContact?

    @Insert
    suspend fun insert(contact: TrustedContact): Long

    @Update
    suspend fun update(contact: TrustedContact): Int

    @Delete
    suspend fun delete(contact: TrustedContact): Int
}

// Member A: singleton Room database shared across the app.
@Database(entities = [TrustedContact::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun contactDao(): TrustedContactDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "safepath.db",
                ).build().also { instance = it }
            }
    }
}
