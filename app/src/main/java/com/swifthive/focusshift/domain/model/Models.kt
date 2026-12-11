package com.swifthive.focusshift.domain.model

import java.time.DayOfWeek

/** 현재 적용되는 시간대 모드. */
enum class AppMode { WORK, PERSONAL }

/** 수동 오버라이드. 시간이 지나면(overrideUntil) 자동으로 해제된다. */
enum class OverrideMode { NONE, FORCE_WORK, FORCE_PERSONAL }

/**
 * 근무 일정. 시각은 자정 기준 분(0..1439).
 * start > end 이면 자정을 넘기는 야간 근무로 본다(예: 22:00~06:00). 그 경우 근무는 '시작한 날'의 요일에 속한다.
 * start == end 이면 근무 시간이 없는 것으로 본다(항상 일상 모드).
 */
data class WorkSchedule(
    val activeDays: Set<DayOfWeek> = DEFAULT_DAYS,
    val workStartMinutes: Int = 9 * 60,
    val workEndMinutes: Int = 18 * 60,
    val manualOverrideMode: OverrideMode = OverrideMode.NONE,
    /** 오버라이드 만료 시각(epoch ms). null 이면 직접 끌 때까지 유지. */
    val overrideUntilEpochMillis: Long? = null,
) {
    companion object {
        val DEFAULT_DAYS: Set<DayOfWeek> = setOf(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
        )
    }
}

/** DataStore 에 저장되는 전체 설정. */
data class FocusSettings(
    val schedule: WorkSchedule = WorkSchedule(),
    /** 글로벌 스위치. 끄면 항상 WORK(아무것도 제어하지 않음). */
    val controlEnabled: Boolean = true,
    /** 방식 B: 일상 시간대 실행 감지 → 차단 화면. */
    val launchBlockEnabled: Boolean = true,
    /** 방식 A: 커스텀 런처 컴포넌트 활성화 여부. */
    val launcherEnabled: Boolean = false,
    /** 마지막으로 모드 전환 안내 알림을 보낸 모드(중복 안내 방지). */
    val lastAnnouncedMode: AppMode? = null,
)

enum class ModeReason { DISABLED, OVERRIDE, SCHEDULE_WORK, SCHEDULE_OFF_HOURS, DAY_OFF }

data class ModeState(
    val mode: AppMode,
    val reason: ModeReason,
    /** 다음 모드 전환 시각(epoch ms). 전환이 없으면 null. */
    val nextTransitionEpochMillis: Long?,
)

/** 제어 대상 앱 설정. snoozeDurationMillis 의 특수값은 [SnoozePolicy] 참고. */
data class MonitoredApp(
    val packageName: String,
    val appLabel: String,
    val isTargetSocialApp: Boolean = true,
    val hideInPersonalMode: Boolean = true,
    val blockLaunchInPersonalMode: Boolean = true,
    val snoozeDurationMillis: Long = SnoozePolicy.UNTIL_WORK,
)

object SnoozePolicy {
    /** 스누즈하지 않고 알림을 지운다(숨김). */
    const val CANCEL = 0L
    /** 다음 근무 시작까지 스누즈. */
    const val UNTIL_WORK = -1L
    const val ONE_HOUR = 60L * 60 * 1000
    const val THREE_HOURS = 3 * ONE_HOUR

    fun label(value: Long): String = when {
        value == CANCEL -> "알림 숨김(삭제)"
        value == UNTIL_WORK -> "출근 시각까지 보류"
        value % ONE_HOUR == 0L -> "${value / ONE_HOUR}시간 보류"
        else -> "${value / 60_000}분 보류"
    }

    val choices = listOf(UNTIL_WORK, ONE_HOUR, THREE_HOURS, CANCEL)
}

enum class NotificationActionType { SNOOZED, CANCELLED, ALLOWED }

data class NotificationActionLog(
    val id: Long = 0,
    val packageName: String,
    val timestamp: Long,
    val actionType: NotificationActionType,
    val modeAtEvent: AppMode,
)

/** 런처 아이콘을 가진(실행 가능한) 설치 앱. */
data class InstalledApp(val packageName: String, val label: String)

/** 업무에 자주 쓰이는 소셜미디어 패키지. '추천' 표시 용도로만 쓴다. */
object KnownSocialApps {
    val packages: Map<String, String> = mapOf(
        "com.instagram.android" to "Instagram",
        "com.instagram.barcelona" to "Threads",
        "com.twitter.android" to "X (Twitter)",
        "com.x.android" to "X",
        "com.facebook.katana" to "Facebook",
        "com.facebook.orca" to "Messenger",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.ss.android.ugc.trill" to "TikTok",
        "com.linkedin.android" to "LinkedIn",
        "com.google.android.youtube" to "YouTube",
        "com.snapchat.android" to "Snapchat",
        "com.reddit.frontpage" to "Reddit",
        "com.nhn.android.band" to "BAND",
    )
}
