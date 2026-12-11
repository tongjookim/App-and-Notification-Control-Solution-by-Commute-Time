package com.swifthive.focusshift.di

import android.content.Context
import androidx.room.Room
import com.swifthive.focusshift.data.local.FocusDatabase
import com.swifthive.focusshift.data.local.MonitoredAppDao
import com.swifthive.focusshift.data.local.NotificationLogDao
import com.swifthive.focusshift.data.local.SettingsDataStore
import com.swifthive.focusshift.data.repository.InstalledAppsRepositoryImpl
import com.swifthive.focusshift.data.repository.MonitoredAppRepositoryImpl
import com.swifthive.focusshift.data.repository.NotificationLogRepositoryImpl
import com.swifthive.focusshift.domain.repository.InstalledAppsRepository
import com.swifthive.focusshift.domain.repository.MonitoredAppRepository
import com.swifthive.focusshift.domain.repository.NotificationLogRepository
import com.swifthive.focusshift.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FocusDatabase =
        Room.databaseBuilder(context, FocusDatabase::class.java, "focus.db").build()

    @Provides fun provideMonitoredAppDao(db: FocusDatabase): MonitoredAppDao = db.monitoredAppDao()
    @Provides fun provideNotificationLogDao(db: FocusDatabase): NotificationLogDao = db.notificationLogDao()

    @Provides fun provideClock(): Clock = SystemDefaultZoneClock
}

/** 시간대를 호출할 때마다 다시 읽는 Clock. Clock.systemDefaultZone() 은 생성 시점 시간대로 고정되어 해외 출장 시 어긋난다. */
private object SystemDefaultZoneClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()
    override fun withZone(zone: ZoneId): Clock = Clock.system(zone)
    override fun instant(): Instant = Instant.now()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds abstract fun bindSettings(impl: SettingsDataStore): SettingsRepository
    @Binds abstract fun bindMonitoredApps(impl: MonitoredAppRepositoryImpl): MonitoredAppRepository
    @Binds abstract fun bindLogs(impl: NotificationLogRepositoryImpl): NotificationLogRepository
    @Binds abstract fun bindInstalledApps(impl: InstalledAppsRepositoryImpl): InstalledAppsRepository
}
