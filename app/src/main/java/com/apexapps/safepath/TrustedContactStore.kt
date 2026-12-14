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

@Entity(tableName = "trusted_contacts")
data class TrustedContact(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nickname: String,
    val phone: String,
)

@Dao
interface TrustedContactDao {
    @Query("SELECT * FROM trusted_contacts ORDER BY nickname COLLATE NOCASE, id")
    fun observeAll(): Flow<List<TrustedContact>>

    @Insert
    suspend fun insert(contact: TrustedContact): Long

    @Update
    suspend fun update(contact: TrustedContact): Int

    @Delete
    suspend fun delete(contact: TrustedContact): Int
}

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

private val mobilePattern = Regex("01(?:1[0-9]{8}|[02-9][0-9]{7})")
private val phoneSeparators = Regex("[\\s-]+")

internal fun normalizeMalaysianMobile(input: String): String? {
    val compactNumber = input.trim().replace(phoneSeparators, "")
    val localNumber = if (compactNumber.startsWith("+60")) {
        "0" + compactNumber.substring(3)
    } else {
        compactNumber
    }
    return localNumber.takeIf(mobilePattern::matches)
}
