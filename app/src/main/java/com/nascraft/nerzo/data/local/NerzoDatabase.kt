package com.nascraft.nerzo.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Entity(tableName = "shop_snapshot_cache")
data class SnapshotCacheEntity(
    @PrimaryKey val cacheKey: String = "active_workspace",
    val snapshotJson: String,
    val updatedAtMs: Long
)

@Entity(tableName = "pending_mutations")
data class PendingMutationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val method: String,
    val path: String,
    val bodyJson: String,
    val createdAtMs: Long,
    val ownerPhone: String = "",
    val shopCode: String = ""
)

@Dao
interface NerzoLocalDao {
    @Query("SELECT * FROM shop_snapshot_cache WHERE cacheKey = :key LIMIT 1")
    suspend fun getSnapshotCache(key: String = "active_workspace"): SnapshotCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSnapshotCache(entity: SnapshotCacheEntity)

    @Query("DELETE FROM shop_snapshot_cache")
    suspend fun deleteSnapshotCache()

    @Query("SELECT * FROM pending_mutations ORDER BY id ASC")
    suspend fun getPendingMutations(): List<PendingMutationEntity>

    @Insert
    suspend fun enqueueMutation(mutation: PendingMutationEntity): Long

    @Query("DELETE FROM pending_mutations WHERE id = :id")
    suspend fun deleteMutation(id: Long)

    @Query("DELETE FROM pending_mutations")
    suspend fun clearMutations()
}

@Database(
    entities = [SnapshotCacheEntity::class, PendingMutationEntity::class],
    version = 2,
    exportSchema = false
)
abstract class NerzoDatabase : RoomDatabase() {
    abstract fun localDao(): NerzoLocalDao

    companion object {
        const val DB_NAME = "nerzo_secure_v2.db"
        private const val LEGACY_DB_NAME = "nerzo_local.db"

        @Volatile
        private var instance: NerzoDatabase? = null

        fun getInstance(context: Context, passphrase: ByteArray): NerzoDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildEncryptedDatabase(context.applicationContext, passphrase)
                    .also { instance = it }
            }
        }

        private fun buildEncryptedDatabase(context: Context, passphrase: ByteArray): NerzoDatabase {
            System.loadLibrary("sqlcipher")
            // Cleanly discard pre-SQLCipher plaintext cache from earlier phases
            context.deleteDatabase(LEGACY_DB_NAME)

            fun createDb(): NerzoDatabase {
                val factory = SupportOpenHelperFactory(passphrase.copyOf())
                return Room.databaseBuilder(
                    context,
                    NerzoDatabase::class.java,
                    DB_NAME
                )
                    .openHelperFactory(factory)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
            }

            val candidate = createDb()
            return try {
                // Verify database key & schema integrity eagerly; recover cleanly if stale/corrupted
                candidate.openHelper.writableDatabase
                candidate
            } catch (_: Throwable) {
                runCatching { candidate.close() }
                context.deleteDatabase(DB_NAME)
                createDb()
            }
        }
    }
}
