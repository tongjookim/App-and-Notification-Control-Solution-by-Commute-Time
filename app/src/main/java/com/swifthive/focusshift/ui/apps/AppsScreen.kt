package com.swifthive.focusshift.ui.apps

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.swifthive.focusshift.domain.model.InstalledApp
import com.swifthive.focusshift.domain.model.KnownSocialApps
import com.swifthive.focusshift.domain.model.MonitoredApp
import com.swifthive.focusshift.domain.model.SnoozePolicy
import com.swifthive.focusshift.domain.repository.InstalledAppsRepository
import com.swifthive.focusshift.domain.repository.MonitoredAppRepository
import com.swifthive.focusshift.ui.common.AppIcon
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AppRow(val app: InstalledApp, val monitored: MonitoredApp?, val suggested: Boolean)
data class AppsUiState(val loading: Boolean = true, val query: String = "", val rows: List<AppRow> = emptyList())

@HiltViewModel
class AppsViewModel @Inject constructor(
    private val installedAppsRepository: InstalledAppsRepository,
    private val monitoredAppRepository: MonitoredAppRepository,
) : ViewModel() {
    private val installed = MutableStateFlow<List<InstalledApp>?>(null)
    private val query = MutableStateFlow("")

    val uiState: StateFlow<AppsUiState> = combine(installed, monitoredAppRepository.apps, query) { apps, monitored, q ->
        if (apps == null) return@combine AppsUiState(loading = true, query = q)
        val byPkg = monitored.associateBy { it.packageName }
        val rows = apps
            .filter { q.isBlank() || it.label.contains(q, ignoreCase = true) || it.packageName.contains(q, ignoreCase = true) }
            .map { AppRow(it, byPkg[it.packageName], it.packageName in KnownSocialApps.packages) }
            // 선택된 앱 → 추천 소셜미디어 → 나머지 순
            .sortedWith(compareBy({ it.monitored == null }, { !it.suggested }, { it.app.label.lowercase() }))
        AppsUiState(loading = false, query = q, rows = rows)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppsUiState())

    init { reload() }

    fun reload() = viewModelScope.launch { installed.value = installedAppsRepository.launchableApps() }
    fun setQuery(q: String) { query.value = q }

    fun setTarget(app: InstalledApp, target: Boolean) = viewModelScope.launch {
        if (target) monitoredAppRepository.upsert(MonitoredApp(app.packageName, app.label))
        else monitoredAppRepository.remove(app.packageName)
    }

    fun update(app: MonitoredApp) = viewModelScope.launch { monitoredAppRepository.upsert(app) }
}

@Composable
fun AppsScreen(viewModel: AppsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.query, onValueChange = viewModel::setQuery, singleLine = true,
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            placeholder = { Text("앱 이름 검색") },
            modifier = Modifier.fillMaxWidth().padding(16.dp, 8.dp),
        )
        if (state.loading) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(32.dp)); return
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(state.rows, key = { it.app.packageName }) { row ->
                AppCard(row, onTarget = { viewModel.setTarget(row.app, it) }, onUpdate = viewModel::update)
            }
        }
    }
}

@Composable
private fun AppCard(row: AppRow, onTarget: (Boolean) -> Unit, onUpdate: (MonitoredApp) -> Unit) {
    val m = row.monitored
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onTarget(m == null) }) {
                AppIcon(row.app.packageName)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(row.app.label, style = MaterialTheme.typography.bodyLarge)
                    Text(row.app.packageName, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (row.suggested && m == null) SuggestionChip(onClick = { onTarget(true) }, label = { Text("추천") })
                Checkbox(checked = m != null, onCheckedChange = onTarget)
            }
            if (m != null) {
                Text("일상 시간대 알림 처리", style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SnoozePolicy.choices.forEach { v ->
                        FilterChip(selected = m.snoozeDurationMillis == v, onClick = { onUpdate(m.copy(snoozeDurationMillis = v)) },
                            label = { Text(SnoozePolicy.label(v)) })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = m.hideInPersonalMode, onClick = { onUpdate(m.copy(hideInPersonalMode = !m.hideInPersonalMode)) },
                        label = { Text("런처에서 숨김") })
                    FilterChip(selected = m.blockLaunchInPersonalMode,
                        onClick = { onUpdate(m.copy(blockLaunchInPersonalMode = !m.blockLaunchInPersonalMode)) },
                        label = { Text("실행 시 차단 화면") })
                }
            }
        }
    }
}
