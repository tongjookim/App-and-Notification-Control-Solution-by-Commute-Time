package com.swifthive.focusshift.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.swifthive.focusshift.data.local.MonitoredAppDao
import com.swifthive.focusshift.data.local.MonitoredAppEntity
import com.swifthive.focusshift.data.local.NotificationActionLogEntity
import com.swifthive.focusshift.data.local.NotificationLogDao
import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.InstalledApp
import com.swifthive.focusshift.domain.model.MonitoredApp
import com.swifthive.focusshift.domain.model.NotificationActionLog
import com.swifthive.focusshift.domain.model.NotificationActionType
import com.swifthive.focusshift.domain.repository.InstalledAppsRepository
import com.swifthive.focusshift.domain.repository.MonitoredAppRepository
import com.swifthive.focusshift.domain.repository.NotificationLogRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MonitoredAppRepositoryImpl @Inject constructor(
    private val dao: MonitoredAppDao,
) : MonitoredAppRepository {
    override val apps: Flow<List<MonitoredApp>> = dao.observeAll().map { list -> list.map { it.toDomain() } }
    override suspend fun upsert(app: MonitoredApp) = dao.upsert(app.toEntity())
    override suspend fun remove(packageName: String) = dao.delete(packageName)
}

@Singleton
class NotificationLogRepositoryImpl @Inject constructor(
    private val dao: NotificationLogDao,
) : NotificationLogRepository {
    override fun recent(limit: Int): Flow<List<NotificationActionLog>> =
        dao.observeRecent(limit).map { list -> list.mapNotNull { it.toDomainOrNull() } }
    override suspend fun add(log: NotificationActionLog) = dao.insert(
        NotificationActionLogEntity(
            packageName = log.packageName,
            timestamp = log.timestamp,
            actionType = log.actionType.name,
            modeAtEvent = log.modeAtEvent.name,
        )
    )
    override suspend fun deleteOlderThan(epochMillis: Long) = dao.deleteOlderThan(epochMillis)
    override suspend fun clear() = dao.clear()
}

@Singleton
class InstalledAppsRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : InstalledAppsRepository {
    override suspend fun launchableApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val infos = if (Build.VERSION.SDK_INT >= 33) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.queryIntentActivities(intent, 0)
        }
        infos.asSequence()
            .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()
    }
}

private fun MonitoredAppEntity.toDomain() = MonitoredApp(
    packageName, appLabel, isTargetSocialApp, hideInPersonalMode, blockLaunchInPersonalMode, snoozeDurationMillis,
)

private fun MonitoredApp.toEntity() = MonitoredAppEntity(
    packageName, appLabel, isTargetSocialApp, hideInPersonalMode, blockLaunchInPersonalMode, snoozeDurationMillis,
)

private fun NotificationActionLogEntity.toDomainOrNull(): NotificationActionLog? {
    val type = runCatching { NotificationActionType.valueOf(actionType) }.getOrNull() ?: return null
    val mode = runCatching { AppMode.valueOf(modeAtEvent) }.getOrNull() ?: return null
    return NotificationActionLog(id, packageName, timestamp, type, mode)
}
