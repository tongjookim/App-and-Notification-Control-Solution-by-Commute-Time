package com.swifthive.focusshift.domain

import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.ModeReason
import com.swifthive.focusshift.domain.model.ModeState
import com.swifthive.focusshift.domain.model.MonitoredApp
import com.swifthive.focusshift.domain.model.SnoozePolicy
import com.swifthive.focusshift.domain.usecase.NotificationDecision
import com.swifthive.focusshift.domain.usecase.NotificationPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationPolicyTest {
    private val own = "com.swifthive.focusshift"
    private val insta = MonitoredApp("com.instagram.android", "Instagram")
    private val now = 1_000_000_000L
    private val personal = ModeState(AppMode.PERSONAL, ModeReason.SCHEDULE_OFF_HOURS, now + 3_600_000)
    private val work = ModeState(AppMode.WORK, ModeReason.SCHEDULE_WORK, now + 3_600_000)

    private fun decide(app: MonitoredApp? = insta, state: ModeState = personal, pkg: String = insta.packageName,
                       ongoing: Boolean = false) = NotificationPolicy.decide(pkg, ongoing, own, app, state, now)

    @Test fun `일상 모드 기본값은 출근 시각까지 스누즈`() =
        assertEquals(NotificationDecision.Snooze(3_600_000), decide())

    @Test fun `근무 모드는 통과`() = assertEquals(NotificationDecision.Allow, decide(state = work))

    @Test fun `대상이 아닌 앱과 해제된 앱은 무시`() {
        assertEquals(NotificationDecision.Ignore, decide(app = null))
        assertEquals(NotificationDecision.Ignore, decide(app = insta.copy(isTargetSocialApp = false)))
    }

    @Test fun `자기 앱·시스템·진행 중 알림은 무시`() {
        assertEquals(NotificationDecision.Ignore, decide(pkg = own))
        assertEquals(NotificationDecision.Ignore, decide(pkg = "com.android.systemui"))
        assertEquals(NotificationDecision.Ignore, decide(ongoing = true))
    }

    @Test fun `숨김 정책은 Cancel, 고정 시간은 그 시간만큼`() {
        assertEquals(NotificationDecision.Cancel, decide(app = insta.copy(snoozeDurationMillis = SnoozePolicy.CANCEL)))
        assertEquals(NotificationDecision.Snooze(SnoozePolicy.THREE_HOURS),
            decide(app = insta.copy(snoozeDurationMillis = SnoozePolicy.THREE_HOURS)))
    }

    @Test fun `출근 시각을 모르면 대체 시간, 너무 짧으면 최소 1분`() {
        assertEquals(NotificationDecision.Snooze(NotificationPolicy.FALLBACK_SNOOZE_MILLIS),
            decide(state = personal.copy(nextTransitionEpochMillis = null)))
        assertEquals(NotificationDecision.Snooze(60_000),
            decide(state = personal.copy(nextTransitionEpochMillis = now + 5_000)))
    }
}
