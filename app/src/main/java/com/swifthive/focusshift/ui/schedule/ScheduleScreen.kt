package com.swifthive.focusshift.ui.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.swifthive.focusshift.domain.model.WorkSchedule
import com.swifthive.focusshift.domain.repository.SettingsRepository
import com.swifthive.focusshift.system.ModeSync
import com.swifthive.focusshift.ui.common.minutesToText
import com.swifthive.focusshift.ui.common.shortKo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import javax.inject.Inject

@HiltViewModel
class ScheduleViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val modeSync: ModeSync,
) : ViewModel() {
    val schedule: StateFlow<WorkSchedule?> = settingsRepository.settings.map { it.schedule }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun update(transform: (WorkSchedule) -> WorkSchedule) = viewModelScope.launch {
        settingsRepository.updateSchedule(transform)
        modeSync.sync()
    }

    fun toggleDay(day: DayOfWeek) = update {
        it.copy(activeDays = if (day in it.activeDays) it.activeDays - day else it.activeDays + day)
    }
    fun setStart(minutes: Int) = update { it.copy(workStartMinutes = minutes) }
    fun setEnd(minutes: Int) = update { it.copy(workEndMinutes = minutes) }
}

private enum class Editing { START, END }

@Composable
fun ScheduleScreen(viewModel: ScheduleViewModel = hiltViewModel()) {
    val schedule by viewModel.schedule.collectAsStateWithLifecycle()
    val s = schedule ?: return
    var editing by remember { mutableStateOf<Editing?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("근무 시간", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { editing = Editing.START }) {
                        Text("출근 ${minutesToText(s.workStartMinutes)}", style = MaterialTheme.typography.titleLarge)
                    }
                    Text("~")
                    OutlinedButton(onClick = { editing = Editing.END }) {
                        Text("퇴근 ${minutesToText(s.workEndMinutes)}", style = MaterialTheme.typography.titleLarge)
                    }
                }
                val note = when {
                    s.workStartMinutes == s.workEndMinutes -> "출근과 퇴근 시각이 같으면 근무 시간이 없는 것으로 봅니다(항상 일상 모드)."
                    s.workStartMinutes > s.workEndMinutes -> "자정을 넘기는 야간 근무로 적용됩니다. 근무는 시작한 날의 요일에 속합니다."
                    else -> "이 시간 밖과 휴무일에는 일상 모드가 됩니다."
                }
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("근무 요일", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DayOfWeek.entries.forEach { day ->
                        FilterChip(selected = day in s.activeDays, onClick = { viewModel.toggleDay(day) },
                            label = { Text(day.shortKo()) })
                    }
                }
                Text("선택하지 않은 요일은 하루 종일 일상 모드입니다.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    editing?.let { which ->
        val initial = if (which == Editing.START) s.workStartMinutes else s.workEndMinutes
        TimeDialog(
            title = if (which == Editing.START) "출근 시각" else "퇴근 시각",
            initialMinutes = initial,
            onDismiss = { editing = null },
            onConfirm = { m ->
                if (which == Editing.START) viewModel.setStart(m) else viewModel.setEnd(m)
                editing = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: String, initialMinutes: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = initialMinutes / 60, initialMinute = initialMinutes % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) { Text("확인") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
