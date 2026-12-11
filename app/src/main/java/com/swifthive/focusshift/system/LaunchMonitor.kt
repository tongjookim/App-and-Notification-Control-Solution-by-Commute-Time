package com.swifthive.focusshift.system

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.FocusSettings
import com.swifthive.focusshift.domain.model.ModeState
import com.swifthive.focusshift.domain.model.MonitoredApp
import com.swifthive.focusshift.ui.block.BlockOverlayActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext
import javax.inject.Inject

/**
 * 방식 B: UsageStatsManager 로 포그라운드 전환을 감지해 일상 시간대에 대상 앱이 열리면 차단 화면을 띄운다.
 *
 * 이 루프는 [FocusNotificationListenerService] 안에서 돈다. 시스템이 바인딩한 알림 리스너는
 * 백그라운드 액티비티 시작 제한(Android 10+)의 예외라서 별도 포그라운드 서비스 없이 차단 화면을 띄울 수 있다.
 */
class LaunchMonitor @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val permissions: PermissionChecker,
    private val launchGate: LaunchGate,
) {
    private val usm = context.getSystemService(UsageStatsManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)

    suspend fun run(
        settings: StateFlow<FocusSettings>,
        mode: StateFlow<ModeState?>,
        targets: StateFlow<Map<String, MonitoredApp>>,
    ) {
        var lastQuery = System.currentTimeMillis()
        var lastForeground: String? = null
        while (coroutineContext.isActive) {
            val active = settings.value.launchBlockEnabled &&
                mode.value?.mode == AppMode.PERSONAL &&
                power.isInteractive &&
                permissions.hasUsageAccess()
            if (!active) {
                lastQuery = System.currentTimeMillis()
                lastForeground = null
                delay(IDLE_INTERVAL)
                continue
            }
            val now = System.currentTimeMillis()
            val pkg = latestForegroundPackage(lastQuery - OVERLAP, now)
            lastQuery = now
            if (pkg != null && pkg != lastForeground) {
                lastForeground = pkg
                val app = targets.value[pkg]
                if (pkg != context.packageName && app != null && app.isTargetSocialApp &&
                    app.blockLaunchInPersonalMode && !launchGate.isAllowed(pkg)
                ) {
                    showBlockScreen(app, mode.value?.nextTransitionEpochMillis)
                }
            }
            delay(ACTIVE_INTERVAL)
        }
    }

    @Suppress("DEPRECATION") // MOVE_TO_FOREGROUND(=ACTIVITY_RESUMED, 값 1) 는 minSdk 26 호환을 위해 사용
    private fun latestForegroundPackage(from: Long, to: Long): String? {
        val events = usm.queryEvents(from, to) ?: return null
        val e = UsageEvents.Event()
        var latest: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) latest = e.packageName
        }
        return latest
    }

    private fun showBlockScreen(app: MonitoredApp, nextWorkMillis: Long?) {
        val intent = Intent(context, BlockOverlayActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            .putExtra(BlockOverlayActivity.EXTRA_PACKAGE, app.packageName)
            .putExtra(BlockOverlayActivity.EXTRA_LABEL, app.appLabel)
            .putExtra(BlockOverlayActivity.EXTRA_NEXT_WORK, nextWorkMillis ?: -1L)
        context.startActivity(intent)
    }

    private companion object {
        const val ACTIVE_INTERVAL = 800L
        const val IDLE_INTERVAL = 5_000L
        /** 이벤트 기록 지연을 흡수하기 위한 겹침 구간. */
        const val OVERLAP = 2_000L
    }
}
