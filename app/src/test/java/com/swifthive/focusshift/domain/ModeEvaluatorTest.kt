package com.swifthive.focusshift.domain

import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.FocusSettings
import com.swifthive.focusshift.domain.model.ModeReason
import com.swifthive.focusshift.domain.model.OverrideMode
import com.swifthive.focusshift.domain.model.WorkSchedule
import com.swifthive.focusshift.domain.usecase.ModeEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.TUESDAY
import java.time.ZoneId
import java.time.ZonedDateTime

class ModeEvaluatorTest {
    private val evaluator = ModeEvaluator()
    private val zone = ZoneId.of("Asia/Seoul")
    // 2026-12-07 은 월요일
    private fun at(day: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone)
    private fun millis(z: ZonedDateTime) = z.toInstant().toEpochMilli()
    private val weekday = FocusSettings()

    @Test fun `평일 근무 시간은 WORK`() {
        val s = evaluator.evaluate(weekday, at(7, 9, 0))
        assertEquals(AppMode.WORK, s.mode)
        assertEquals(ModeReason.SCHEDULE_WORK, s.reason)
        assertEquals(millis(at(7, 18)), s.nextTransitionEpochMillis)
    }

    @Test fun `퇴근 시각 정각부터 PERSONAL, 다음 전환은 다음날 출근`() {
        val s = evaluator.evaluate(weekday, at(7, 18, 0))
        assertEquals(AppMode.PERSONAL, s.mode)
        assertEquals(ModeReason.SCHEDULE_OFF_HOURS, s.reason)
        assertEquals(millis(at(8, 9)), s.nextTransitionEpochMillis)
    }

    @Test fun `금요일 퇴근 후 다음 전환은 월요일 출근`() {
        val s = evaluator.evaluate(weekday, at(11, 19)) // 금
        assertEquals(millis(at(14, 9)), s.nextTransitionEpochMillis)
    }

    @Test fun `주말은 DAY_OFF`() {
        val s = evaluator.evaluate(weekday, at(12, 11)) // 토
        assertEquals(AppMode.PERSONAL, s.mode)
        assertEquals(ModeReason.DAY_OFF, s.reason)
    }

    @Test fun `야간 근무는 자정을 넘겨 이어지고 시작 요일에 속한다`() {
        val night = WorkSchedule(activeDays = setOf(FRIDAY), workStartMinutes = 22 * 60, workEndMinutes = 6 * 60)
        assertTrue(evaluator.isWorkTime(night, at(11, 23)))   // 금 23시
        assertTrue(evaluator.isWorkTime(night, at(12, 5)))    // 토 05시 (금요일 근무의 연장)
        assertFalse(evaluator.isWorkTime(night, at(12, 6)))   // 토 06시 종료
        assertFalse(evaluator.isWorkTime(night, at(12, 23)))  // 토 23시: 토요일은 근무일 아님
        assertFalse(evaluator.isWorkTime(night, at(11, 5)))   // 금 05시: 목요일 근무 없음
        assertEquals(at(12, 6), evaluator.nextScheduleTransition(night, at(11, 23)))
    }

    @Test fun `출퇴근 시각이 같거나 요일이 없으면 전환 없음`() {
        val same = WorkSchedule(workStartMinutes = 540, workEndMinutes = 540)
        assertNull(evaluator.nextScheduleTransition(same, at(7, 9)))
        val noDays = WorkSchedule(activeDays = emptySet())
        val s = evaluator.evaluate(FocusSettings(schedule = noDays), at(7, 10))
        assertEquals(AppMode.PERSONAL, s.mode)
        assertNull(s.nextTransitionEpochMillis)
    }

    @Test fun `오버라이드는 만료 전까지만 우선한다`() {
        val until = millis(at(7, 21))
        val settings = FocusSettings(schedule = WorkSchedule(manualOverrideMode = OverrideMode.FORCE_WORK,
            overrideUntilEpochMillis = until))
        val during = evaluator.evaluate(settings, at(7, 20))
        assertEquals(AppMode.WORK, during.mode)
        assertEquals(ModeReason.OVERRIDE, during.reason)
        assertEquals(until, during.nextTransitionEpochMillis)
        assertEquals(AppMode.PERSONAL, evaluator.evaluate(settings, at(7, 21)).mode)
    }

    @Test fun `만료 없는 강제 일상 모드`() {
        val settings = FocusSettings(schedule = WorkSchedule(manualOverrideMode = OverrideMode.FORCE_PERSONAL))
        assertEquals(AppMode.PERSONAL, evaluator.evaluate(settings, at(8, 10)).mode)
    }

    @Test fun `글로벌 스위치가 꺼지면 항상 WORK`() {
        val s = evaluator.evaluate(FocusSettings(controlEnabled = false), at(12, 23))
        assertEquals(AppMode.WORK, s.mode)
        assertEquals(ModeReason.DISABLED, s.reason)
    }

    @Test fun `요일 일부만 근무`() {
        val s = WorkSchedule(activeDays = setOf(MONDAY, TUESDAY))
        assertTrue(evaluator.isWorkTime(s, at(8, 10)))  // 화
        assertFalse(evaluator.isWorkTime(s, at(9, 10))) // 수
        assertFalse(evaluator.isWorkTime(s.copy(activeDays = setOf(SATURDAY)), at(7, 10)))
    }
}
