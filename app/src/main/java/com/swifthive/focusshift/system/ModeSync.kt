package com.swifthive.focusshift.system

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.swifthive.focusshift.MainActivity
import com.swifthive.focusshift.R
import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.ModeState
import com.swifthive.focusshift.domain.repository.SettingsRepository
import com.swifthive.focusshift.domain.usecase.ModeEvaluator
import com.swifthive.focusshift.ui.common.formatTime
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 모드 정합성 보정의 단일 진입점. 알람·부팅·시간 변경·WorkManager·설정 저장이 모두 이 함수를 부른다.
 * 1) 현재 모드 계산 → 2) 바뀌었으면 전환 안내 알림 → 3) 다음 전환 시각에 알람 예약 → 4) 리스너 재바인딩 요청.
 */
@Singleton
class ModeSync @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val evaluator: ModeEvaluator,
    private val permissions: PermissionChecker,
    private val clock: Clock,
) {
    suspend fun sync(announce: Boolean = true): ModeState {
        val settings = settingsRepository.settings.first()
        val state = evaluator.evaluate(settings, ZonedDateTime.now(clock))
        if (settings.lastAnnouncedMode != state.mode) {
            if (announce && settings.lastAnnouncedMode != null) announce(state)
            settingsRepository.setLastAnnouncedMode(state.mode)
        }
        scheduleNext(state.nextTransitionEpochMillis)
        if (permissions.hasNotificationListener()) FocusNotificationListenerService.rebind(context)
        return state
    }

    private fun scheduleNext(atMillis: Long?) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, REQUEST_ALARM, Intent(context, ModeAlarmReceiver::class.java).setAction(ModeAlarmReceiver.ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.cancel(pi)
        if (atMillis == null) return
        // 경계 직후에 깨도록 1초 여유. 정확 알람 권한이 없으면 부정확 알람으로 대체한다
        // (알림 리스너는 자체적으로 60초마다 재평가하므로 기능은 유지되고 안내 알림만 늦어질 수 있다).
        val trigger = atMillis + 1_000
        if (permissions.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
        }
    }

    private fun announce(state: ModeState) {
        if (!permissions.canPostNotifications()) return
        ensureChannel()
        val (title, body) = when (state.mode) {
            AppMode.PERSONAL -> "일상 모드 시작" to
                (state.nextTransitionEpochMillis?.let { "소셜미디어 알림을 ${formatTime(it)}까지 보류합니다." }
                    ?: "소셜미디어 알림을 보류합니다.")
            AppMode.WORK -> "근무 모드 시작" to "소셜미디어 알림과 앱을 정상적으로 사용할 수 있습니다."
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_mode)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n)
        } catch (_: SecurityException) { /* 권한이 막 회수된 경우 */ }
    }

    private fun ensureChannel() {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "모드 전환 안내", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private companion object {
        const val CHANNEL_ID = "mode_change"
        const val NOTIFICATION_ID = 1001
        const val REQUEST_ALARM = 2001
    }
}
