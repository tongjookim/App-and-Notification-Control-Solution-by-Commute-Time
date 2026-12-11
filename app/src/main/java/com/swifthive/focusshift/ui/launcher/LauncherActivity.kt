package com.swifthive.focusshift.ui.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.swifthive.focusshift.MainActivity
import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.InstalledApp
import com.swifthive.focusshift.domain.model.ModeState
import com.swifthive.focusshift.domain.repository.InstalledAppsRepository
import com.swifthive.focusshift.domain.repository.MonitoredAppRepository
import com.swifthive.focusshift.domain.usecase.ObserveModeUseCase
import com.swifthive.focusshift.ui.common.AppIcon
import com.swifthive.focusshift.ui.common.labelKo
import com.swifthive.focusshift.ui.common.reasonKo
import com.swifthive.focusshift.ui.theme.FocusShiftTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LauncherUiState(val mode: ModeState? = null, val apps: List<InstalledApp> = emptyList(), val hiddenCount: Int = 0)

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val installedAppsRepository: InstalledAppsRepository,
    monitoredAppRepository: MonitoredAppRepository,
    observeMode: ObserveModeUseCase,
) : ViewModel() {
    private val installed = MutableStateFlow<List<InstalledApp>>(emptyList())

    /** 일상 모드에서 hideInPersonalMode 인 대상 앱을 목록에서 뺀다. */
    val uiState: StateFlow<LauncherUiState> =
        combine(observeMode(), installed, monitoredAppRepository.apps) { mode, apps, monitored ->
            val hidden = if (mode.mode == AppMode.PERSONAL) {
                monitored.filter { it.isTargetSocialApp && it.hideInPersonalMode }.map { it.packageName }.toSet()
            } else emptySet()
            val visible = apps.filter { it.packageName !in hidden }
            LauncherUiState(mode, visible, apps.size - visible.size)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LauncherUiState())

    /** 앱 설치/삭제를 반영하도록 화면에 돌아올 때마다 다시 읽는다. */
    fun refresh() = viewModelScope.launch { installed.value = installedAppsRepository.launchableApps() }
}

/** 방식 A: 시간대별로 대상 앱을 숨기는 단순 홈 화면. 기본 비활성 컴포넌트이며 사용자가 켜야 홈 선택지에 나온다. */
@AndroidEntryPoint
class LauncherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FocusShiftTheme {
                val vm: LauncherViewModel = hiltViewModel()
                val state by vm.uiState.collectAsStateWithLifecycle()
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh() }
                BackHandler { /* 홈 화면에서는 뒤로가기를 무시 */ }
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            Text(state.mode?.mode?.labelKo() ?: "", style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold)
                            Text(state.mode?.reasonKo() ?: "", style = MaterialTheme.typography.bodySmall)
                            if (state.hiddenCount > 0) Text("일상 모드라 앱 ${state.hiddenCount}개를 숨겼습니다",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(80.dp),
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(state.apps, key = { it.packageName }) { app ->
                                Column(
                                    Modifier.combinedClickable(
                                        onClick = { launch(app.packageName) },
                                        onLongClick = {
                                            startActivity(Intent(this@LauncherActivity, MainActivity::class.java))
                                        },
                                    ).padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    AppIcon(app.packageName, size = 48.dp)
                                    Text(app.label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun launch(pkg: String) {
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
    }
}
