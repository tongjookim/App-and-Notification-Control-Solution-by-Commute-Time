package com.swifthive.focusshift.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "monitored_apps")
data class MonitoredAppEntity(
    @PrimaryKey val packageName: String,
    val appLabel: String,
    val isTargetSocialApp: Boolean,
    val hideInPersonalMode: Boolean,
    val blockLaunchInPersonalMode: Boolean,
    val snoozeDurationMillis: Long,
)

@Entity(tableName = "notification_action_logs", indices = [Index("timestamp")])
data class NotificationActionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val timestamp: Long,
    /** SNOOZED / CANCELLED / ALLOWED */
    val actionType: String,
    /** WORK / PERSONAL */
    val modeAtEvent: String,
)

@Dao
interface MonitoredAppDao {
    @Query("SELECT * FROM monitored_apps ORDER BY appLabel COLLATE NOCASE")
    fun observeAll(): Flow<List<MonitoredAppEntity>>

    @Upsert
    suspend fun upsert(entity: MonitoredAppEntity)

    @Query("DELETE FROM monitored_apps WHERE packageName = :packageName")
    suspend fun delete(packageName: String)
}

@Dao
interface NotificationLogDao {
    @Query("SELECT * FROM notification_action_logs ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<NotificationActionLogEntity>>

    @Insert
    suspend fun insert(entity: NotificationActionLogEntity)

    @Query("DELETE FROM notification_action_logs WHERE timestamp < :epochMillis")
    suspend fun deleteOlderThan(epochMillis: Long)

    @Query("DELETE FROM notification_action_logs")
    suspend fun clear()
}

@Database(
    entities = [MonitoredAppEntity::class, NotificationActionLogEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class FocusDatabase : RoomDatabase() {
    abstract fun monitoredAppDao(): MonitoredAppDao
    abstract fun notificationLogDao(): NotificationLogDao
}
