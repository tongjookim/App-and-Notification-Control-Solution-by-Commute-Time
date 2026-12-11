package com.swifthive.focusshift.ui.status

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.swifthive.focusshift.domain.model.FocusSettings
import com.swifthive.focusshift.domain.model.ModeState
import com.swifthive.focusshift.domain.model.OverrideMode
import com.swifthive.focusshift.domain.repository.SettingsRepository
import com.swifthive.focusshift.domain.usecase.ModeEvaluator
import com.swifthive.focusshift.domain.usecase.ObserveModeUseCase
import com.swifthive.focusshift.system.LauncherComponent
import com.swifthive.focusshift.system.ModeSync
import com.swifthive.focusshift.system.PermissionChecker
import com.swifthive.focusshift.system.PermissionStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.ZonedDateTime
import javax.inject.Inject

data class StatusUiState(
    val mode: ModeState? = null,
    val settings: FocusSettings = FocusSettings(),
    val permissions: PermissionStatus = PermissionStatus(),
    val isDefaultHome: Boolean = false,
)

@HiltViewModel
class StatusViewModel @Inject constructor(
    application: Application,
    observeMode: ObserveModeUseCase,
    private val settingsRepository: SettingsRepository,
    private val evaluator: ModeEvaluator,
    private val modeSync: ModeSync,
    val permissionChecker: PermissionChecker,
    private val clock: Clock,
) : AndroidViewModel(application) {

    private val permissions = MutableStateFlow(permissionChecker.status())
    private val isDefaultHome = MutableStateFlow(LauncherComponent.isDefaultHome(application))

    val uiState: StateFlow<StatusUiState> =
        combine(observeMode(), settingsRepository.settings, permissions, isDefaultHome) { mode, settings, perms, home ->
            StatusUiState(mode, settings, perms, home)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatusUiState())

    /** 설정 화면에서 돌아왔을 때(ON_RESUME) 다시 확인한다. */
    fun refresh() {
        permissions.value = permissionChecker.status()
        isDefaultHome.value = LauncherComponent.isDefaultHome(getApplication())
        viewModelScope.launch { modeSync.sync(announce = false) }
    }

    /**
     * 수동 오버라이드. durationMillis 가 null 이면 '다음 일정 전환까지' 유지한다
     * (예: 퇴근 후 긴급 대응으로 근무 모드를 켜면 다음 출근 시각에 자동 해제).
     */
    fun setOverride(mode: OverrideMode, durationMillis: Long? = null) = viewModelScope.launch {
        val now = ZonedDateTime.now(clock)
        val schedule = settingsRepository.settings.first().schedule
        val until = when {
            mode == OverrideMode.NONE -> null
            durationMillis != null -> now.toInstant().toEpochMilli() + durationMillis
            else -> evaluator.nextScheduleTransition(schedule, now)?.toInstant()?.toEpochMilli()
        }
        settingsRepository.updateSchedule { it.copy(manualOverrideMode = mode, overrideUntilEpochMillis = until) }
        modeSync.sync()
    }

    fun setControlEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setControlEnabled(enabled); modeSync.sync()
    }

    fun setLaunchBlockEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepository.setLaunchBlockEnabled(enabled)
    }

    fun setLauncherEnabled(enabled: Boolean) = viewModelScope.launch {
        LauncherComponent.setEnabled(getApplication(), enabled)
        settingsRepository.setLauncherEnabled(enabled)
    }
}
