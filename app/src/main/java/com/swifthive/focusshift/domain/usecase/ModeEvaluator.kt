package com.swifthive.focusshift.domain.usecase

import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.FocusSettings
import com.swifthive.focusshift.domain.model.ModeReason
import com.swifthive.focusshift.domain.model.ModeState
import com.swifthive.focusshift.domain.model.OverrideMode
import com.swifthive.focusshift.domain.model.WorkSchedule
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * 모드 판별 엔진. 순수 함수이며 안드로이드 의존성이 없다(단위 테스트 대상).
 * 우선순위: 글로벌 스위치 OFF → 수동 오버라이드(만료 전) → 요일·시각 일정.
 */
class ModeEvaluator @Inject constructor() {

    fun evaluate(settings: FocusSettings, now: ZonedDateTime): ModeState {
        if (!settings.controlEnabled) return ModeState(AppMode.WORK, ModeReason.DISABLED, null)

        val schedule = settings.schedule
        val nowMillis = now.toInstant().toEpochMilli()
        val override = schedule.manualOverrideMode
        val until = schedule.overrideUntilEpochMillis
        if (override != OverrideMode.NONE && (until == null || nowMillis < until)) {
            val mode = if (override == OverrideMode.FORCE_WORK) AppMode.WORK else AppMode.PERSONAL
            return ModeState(mode, ModeReason.OVERRIDE, until)
        }

        val working = isWorkTime(schedule, now)
        val next = nextScheduleTransition(schedule, now)?.toInstant()?.toEpochMilli()
        val reason = when {
            working -> ModeReason.SCHEDULE_WORK
            isDayOff(schedule, now) -> ModeReason.DAY_OFF
            else -> ModeReason.SCHEDULE_OFF_HOURS
        }
        return ModeState(if (working) AppMode.WORK else AppMode.PERSONAL, reason, next)
    }

    fun isWorkTime(schedule: WorkSchedule, at: ZonedDateTime): Boolean {
        val start = schedule.workStartMinutes
        val end = schedule.workEndMinutes
        if (start == end) return false
        val minute = at.hour * 60 + at.minute
        val today = at.dayOfWeek in schedule.activeDays
        return if (start < end) {
            today && minute >= start && minute < end
        } else {
            // 야간 근무: [start, 24:00) 은 오늘, [00:00, end) 는 '어제 시작한' 근무
            val yesterday = at.dayOfWeek.minus(1) in schedule.activeDays
            (today && minute >= start) || (yesterday && minute < end)
        }
    }

    private fun isDayOff(schedule: WorkSchedule, at: ZonedDateTime): Boolean {
        if (schedule.workStartMinutes > schedule.workEndMinutes) {
            val minute = at.hour * 60 + at.minute
            if (minute < schedule.workEndMinutes) return at.dayOfWeek.minus(1) !in schedule.activeDays
        }
        return at.dayOfWeek !in schedule.activeDays
    }

    /** 일정만 기준으로 다음 WORK↔PERSONAL 전환 시각. 근무가 전혀 없으면 null. */
    fun nextScheduleTransition(schedule: WorkSchedule, from: ZonedDateTime): ZonedDateTime? {
        if (schedule.activeDays.isEmpty() || schedule.workStartMinutes == schedule.workEndMinutes) return null
        val current = isWorkTime(schedule, from)
        val base = from.toLocalDate()
        // 각 날짜의 시작·종료 경계를 후보로 두고, 상태가 실제로 바뀌는 첫 후보를 찾는다(최대 8일).
        return (0L..8L).asSequence()
            .flatMap { d ->
                listOf(schedule.workStartMinutes, schedule.workEndMinutes).asSequence().map { m ->
                    ZonedDateTime.of(base.plusDays(d), LocalTime.of(m / 60, m % 60), from.zone)
                }
            }
            .filter { it.isAfter(from) }
            .sorted()
            .firstOrNull { isWorkTime(schedule, it) != current }
    }
}
