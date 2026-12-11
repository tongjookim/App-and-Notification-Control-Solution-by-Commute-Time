package com.swifthive.focusshift.domain.repository

import com.swifthive.focusshift.domain.model.FocusSettings
import com.swifthive.focusshift.domain.model.InstalledApp
import com.swifthive.focusshift.domain.model.MonitoredApp
import com.swifthive.focusshift.domain.model.NotificationActionLog
import com.swifthive.focusshift.domain.model.WorkSchedule
import com.swifthive.focusshift.domain.model.AppMode
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<FocusSettings>
    suspend fun updateSchedule(transform: (WorkSchedule) -> WorkSchedule)
    suspend fun setControlEnabled(enabled: Boolean)
    suspend fun setLaunchBlockEnabled(enabled: Boolean)
    suspend fun setLauncherEnabled(enabled: Boolean)
    suspend fun setLastAnnouncedMode(mode: AppMode)
}

interface MonitoredAppRepository {
    val apps: Flow<List<MonitoredApp>>
    suspend fun upsert(app: MonitoredApp)
    suspend fun remove(packageName: String)
}

interface NotificationLogRepository {
    fun recent(limit: Int): Flow<List<NotificationActionLog>>
    suspend fun add(log: NotificationActionLog)
    suspend fun deleteOlderThan(epochMillis: Long)
    suspend fun clear()
}

interface InstalledAppsRepository {
    /** 런처에서 실행 가능한 앱 목록(QUERY_ALL_PACKAGES 없이 <queries> 로 조회). */
    suspend fun launchableApps(): List<InstalledApp>
}
