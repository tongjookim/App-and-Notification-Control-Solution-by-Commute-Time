package com.swifthive.focusshift.ui.logs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.swifthive.focusshift.domain.model.NotificationActionLog
import com.swifthive.focusshift.domain.model.NotificationActionType
import com.swifthive.focusshift.domain.repository.MonitoredAppRepository
import com.swifthive.focusshift.domain.repository.NotificationLogRepository
import com.swifthive.focusshift.ui.common.AppIcon
import com.swifthive.focusshift.ui.common.formatTime
import com.swifthive.focusshift.ui.common.labelKo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class LogsUiState(
    val logs: List<NotificationActionLog> = emptyList(),
    val labels: Map<String, String> = emptyMap(),
    val heldToday: Int = 0,
)

@HiltViewModel
class LogsViewModel @Inject constructor(
    private val logRepository: NotificationLogRepository,
    monitoredAppRepository: MonitoredAppRepository,
) : ViewModel() {
    val uiState: StateFlow<LogsUiState> = combine(logRepository.recent(300), monitoredAppRepository.apps) { logs, apps ->
        val startOfDay = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        LogsUiState(
            logs = logs,
            labels = apps.associate { it.packageName to it.appLabel },
            heldToday = logs.count { it.timestamp >= startOfDay && it.actionType != NotificationActionType.ALLOWED },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogsUiState())

    fun clear() = viewModelScope.launch { logRepository.clear() }
}

@Composable
fun LogsScreen(viewModel: LogsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("오늘 보류·숨긴 알림 ${state.heldToday}건", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = viewModel::clear, enabled = state.logs.isNotEmpty()) { Text("기록 지우기") }
        }
        if (state.logs.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("아직 기록이 없습니다.\n대상 앱을 고르고 알림 접근을 허용하면 여기에 쌓입니다.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return
        }
        LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(state.logs, key = { it.id }) { log ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(log.packageName, size = 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(state.labels[log.packageName] ?: log.packageName, style = MaterialTheme.typography.bodyLarge)
                            Text("${formatTime(log.timestamp)} · ${log.modeAtEvent.labelKo()}",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            when (log.actionType) {
                                NotificationActionType.SNOOZED -> "보류"
                                NotificationActionType.CANCELLED -> "숨김"
                                NotificationActionType.ALLOWED -> "통과"
                            },
                            color = if (log.actionType == NotificationActionType.ALLOWED) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
