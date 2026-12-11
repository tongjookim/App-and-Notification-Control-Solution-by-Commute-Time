package com.swifthive.focusshift.system

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.FocusSettings
import com.swifthive.focusshift.domain.model.ModeState
import com.swifthive.focusshift.domain.model.MonitoredApp
import com.swifthive.focusshift.domain.model.NotificationActionLog
import com.swifthive.focusshift.domain.model.NotificationActionType
import com.swifthive.focusshift.domain.repository.MonitoredAppRepository
import com.swifthive.focusshift.domain.repository.NotificationLogRepository
import com.swifthive.focusshift.domain.repository.SettingsRepository
import com.swifthive.focusshift.domain.usecase.NotificationDecision
import com.swifthive.focusshift.domain.usecase.NotificationPolicy
import com.swifthive.focusshift.domain.usecase.ObserveModeUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 알림 제어 서비스. 일상(PERSONAL) 모드에서 대상 소셜미디어 앱 알림을 스누즈하거나 숨긴다.
 * 실행 감지 루프([LaunchMonitor])도 이 서비스 수명에 붙여 돌린다.
 */
@AndroidEntryPoint
class FocusNotificationListenerService : NotificationListenerService() {

    @Inject lateinit var observeMode: ObserveModeUseCase
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var monitoredAppRepository: MonitoredAppRepository
    @Inject lateinit var logRepository: NotificationLogRepository
    @Inject lateinit var launchMonitor: LaunchMonitor

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var connectionJob: Job? = null

    private val modeState = MutableStateFlow<ModeState?>(null)
    private lateinit var settings: StateFlow<FocusSettings>
    private lateinit var targets: StateFlow<Map<String, MonitoredApp>>

    override fun onCreate() {
        super.onCreate()
        settings = settingsRepository.settings.stateIn(scope, SharingStarted.Eagerly, FocusSettings())
        targets = monitoredAppRepository.apps
            .map { list -> list.filter { it.isTargetSocialApp }.associateBy { it.packageName } }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connectionJob?.cancel()
        connectionJob = scope.launch {
            launch {
                var previous: AppMode? = null
                observeMode().collect { state ->
                    modeState.value = state
                    // 일상 모드로 들어가는 순간, 이미 떠 있는 대상 앱 알림도 정리한다.
                    if (state.mode == AppMode.PERSONAL && previous != AppMode.PERSONAL) sweepActive(state)
                    previous = state.mode
                }
            }
            launch { launchMonitor.run(settings, modeState, targets) }
        }
    }

    override fun onListenerDisconnected() {
        connectionJob?.cancel()
        connectionJob = null
        // 일부 OEM 에서 리스너가 끊긴 채 방치되는 문제 대비
        rebind(this)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val state = modeState.value ?: return
        scope.launch { handle(sbn, state) }
    }

    private suspend fun sweepActive(state: ModeState) {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        active.forEach { handle(it, state) }
    }

    private suspend fun handle(sbn: StatusBarNotification, state: ModeState) {
        val now = System.currentTimeMillis()
        val isOngoing = sbn.isOngoing || (sbn.notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
        val decision = NotificationPolicy.decide(
            packageName = sbn.packageName,
            isOngoing = isOngoing,
            ownPackage = packageName,
            app = targets.value[sbn.packageName],
            state = state,
            nowMillis = now,
        )
        val action = try {
            when (decision) {
                NotificationDecision.Ignore -> return
                NotificationDecision.Allow -> NotificationActionType.ALLOWED
                is NotificationDecision.Snooze -> {
                    snoozeNotification(sbn.key, decision.durationMillis)
                    NotificationActionType.SNOOZED
                }
                NotificationDecision.Cancel -> {
                    cancelNotification(sbn.key)
                    NotificationActionType.CANCELLED
                }
            }
        } catch (e: RuntimeException) {
            // 리스너가 막 끊긴 경우 SecurityException 등이 날 수 있다. 기록만 하고 넘어간다.
            Log.w(TAG, "notification action failed for ${sbn.packageName}", e)
            return
        }
        logRepository.add(NotificationActionLog(packageName = sbn.packageName, timestamp = now,
            actionType = action, modeAtEvent = state.mode))
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusListener"

        fun rebind(context: Context) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(context, FocusNotificationListenerService::class.java)
                )
            }
        }
    }
}
