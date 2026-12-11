package com.swifthive.focusshift.domain.usecase

import com.swifthive.focusshift.domain.model.ModeState
import com.swifthive.focusshift.domain.repository.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * 현재 모드를 흐름으로 낸다. 설정이 바뀌면 즉시, 전환 시각이 되면 그때 다시 계산한다.
 * 시간대·시계 변경에 대비해 최대 60초마다 재평가한다.
 */
class ObserveModeUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val evaluator: ModeEvaluator,
    private val clock: Clock,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<ModeState> = settingsRepository.settings
        .flatMapLatest { settings ->
            flow {
                while (true) {
                    val now = ZonedDateTime.now(clock)
                    val state = evaluator.evaluate(settings, now)
                    emit(state)
                    val untilNext = state.nextTransitionEpochMillis?.let { it - now.toInstant().toEpochMilli() }
                    delay((untilNext ?: MAX_WAIT).coerceIn(1_000L, MAX_WAIT))
                }
            }
        }
        .distinctUntilChanged()

    private companion object { const val MAX_WAIT = 60_000L }
}
