package com.swifthive.focusshift.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.FocusSettings
import com.swifthive.focusshift.domain.model.OverrideMode
import com.swifthive.focusshift.domain.model.WorkSchedule
import com.swifthive.focusshift.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import javax.inject.Inject
import javax.inject.Singleton

private val Context.focusDataStore: DataStore<Preferences> by preferencesDataStore(name = "focus_settings")

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext context: Context,
) : SettingsRepository {

    private val store = context.focusDataStore

    private object Keys {
        val ACTIVE_DAYS = stringSetPreferencesKey("active_days")
        val WORK_START = intPreferencesKey("work_start_minutes")
        val WORK_END = intPreferencesKey("work_end_minutes")
        val OVERRIDE = stringPreferencesKey("manual_override_mode")
        val OVERRIDE_UNTIL = longPreferencesKey("override_until")
        val CONTROL_ENABLED = booleanPreferencesKey("control_enabled")
        val LAUNCH_BLOCK = booleanPreferencesKey("launch_block_enabled")
        val LAUNCHER = booleanPreferencesKey("launcher_enabled")
        val LAST_MODE = stringPreferencesKey("last_announced_mode")
    }

    override val settings: Flow<FocusSettings> = store.data.map { p ->
        val defaults = FocusSettings()
        FocusSettings(
            schedule = WorkSchedule(
                activeDays = p[Keys.ACTIVE_DAYS]
                    ?.mapNotNull { runCatching { DayOfWeek.valueOf(it) }.getOrNull() }?.toSet()
                    ?: WorkSchedule.DEFAULT_DAYS,
                workStartMinutes = p[Keys.WORK_START] ?: defaults.schedule.workStartMinutes,
                workEndMinutes = p[Keys.WORK_END] ?: defaults.schedule.workEndMinutes,
                manualOverrideMode = p[Keys.OVERRIDE]
                    ?.let { runCatching { OverrideMode.valueOf(it) }.getOrNull() } ?: OverrideMode.NONE,
                overrideUntilEpochMillis = p[Keys.OVERRIDE_UNTIL],
            ),
            controlEnabled = p[Keys.CONTROL_ENABLED] ?: defaults.controlEnabled,
            launchBlockEnabled = p[Keys.LAUNCH_BLOCK] ?: defaults.launchBlockEnabled,
            launcherEnabled = p[Keys.LAUNCHER] ?: defaults.launcherEnabled,
            lastAnnouncedMode = p[Keys.LAST_MODE]?.let { runCatching { AppMode.valueOf(it) }.getOrNull() },
        )
    }

    override suspend fun updateSchedule(transform: (WorkSchedule) -> WorkSchedule) {
        store.edit { p ->
            val current = WorkSchedule(
                activeDays = p[Keys.ACTIVE_DAYS]?.mapNotNull { runCatching { DayOfWeek.valueOf(it) }.getOrNull() }
                    ?.toSet() ?: WorkSchedule.DEFAULT_DAYS,
                workStartMinutes = p[Keys.WORK_START] ?: 9 * 60,
                workEndMinutes = p[Keys.WORK_END] ?: 18 * 60,
                manualOverrideMode = p[Keys.OVERRIDE]?.let { runCatching { OverrideMode.valueOf(it) }.getOrNull() }
                    ?: OverrideMode.NONE,
                overrideUntilEpochMillis = p[Keys.OVERRIDE_UNTIL],
            )
            val next = transform(current)
            p[Keys.ACTIVE_DAYS] = next.activeDays.map { it.name }.toSet()
            p[Keys.WORK_START] = next.workStartMinutes.coerceIn(0, 1439)
            p[Keys.WORK_END] = next.workEndMinutes.coerceIn(0, 1439)
            p[Keys.OVERRIDE] = next.manualOverrideMode.name
            val until = next.overrideUntilEpochMillis
            if (until == null) p.remove(Keys.OVERRIDE_UNTIL) else p[Keys.OVERRIDE_UNTIL] = until
        }
    }

    override suspend fun setControlEnabled(enabled: Boolean) { store.edit { it[Keys.CONTROL_ENABLED] = enabled } }
    override suspend fun setLaunchBlockEnabled(enabled: Boolean) { store.edit { it[Keys.LAUNCH_BLOCK] = enabled } }
    override suspend fun setLauncherEnabled(enabled: Boolean) { store.edit { it[Keys.LAUNCHER] = enabled } }
    override suspend fun setLastAnnouncedMode(mode: AppMode) { store.edit { it[Keys.LAST_MODE] = mode.name } }
}
