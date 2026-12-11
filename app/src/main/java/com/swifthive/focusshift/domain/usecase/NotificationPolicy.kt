package com.swifthive.focusshift.domain.usecase

import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.ModeState
import com.swifthive.focusshift.domain.model.MonitoredApp
import com.swifthive.focusshift.domain.model.SnoozePolicy

sealed interface NotificationDecision {
    /** 제어 대상이 아님 — 기록도 하지 않는다. */
    data object Ignore : NotificationDecision
    /** 대상 앱이지만 근무 시간이라 통과(기록함). */
    data object Allow : NotificationDecision
    data class Snooze(val durationMillis: Long) : NotificationDecision
    data object Cancel : NotificationDecision
}

/** 알림 하나에 대한 처리 결정. 순수 함수. */
object NotificationPolicy {
    /** 출근 시각을 알 수 없을 때(근무 요일 없음 등) 쓰는 보류 시간. */
    const val FALLBACK_SNOOZE_MILLIS = 12L * 60 * 60 * 1000
    private const val MIN_SNOOZE_MILLIS = 60_000L

    private val SYSTEM_PACKAGES = setOf("android", "com.android.systemui", "com.android.phone")

    fun decide(
        packageName: String,
        isOngoing: Boolean,
        ownPackage: String,
        app: MonitoredApp?,
        state: ModeState,
        nowMillis: Long,
    ): NotificationDecision {
        // 앱 자체 알림, 필수 시스템 알림, 진행 중(통화·포그라운드 서비스) 알림은 손대지 않는다.
        if (packageName == ownPackage || packageName in SYSTEM_PACKAGES || isOngoing) return NotificationDecision.Ignore
        if (app == null || !app.isTargetSocialApp) return NotificationDecision.Ignore
        if (state.mode == AppMode.WORK) return NotificationDecision.Allow

        return when (val policy = app.snoozeDurationMillis) {
            SnoozePolicy.CANCEL -> NotificationDecision.Cancel
            SnoozePolicy.UNTIL_WORK -> {
                val next = state.nextTransitionEpochMillis
                val duration = if (next == null) FALLBACK_SNOOZE_MILLIS else next - nowMillis
                NotificationDecision.Snooze(duration.coerceAtLeast(MIN_SNOOZE_MILLIS))
            }
            else -> NotificationDecision.Snooze(policy.coerceAtLeast(MIN_SNOOZE_MILLIS))
        }
    }
}
