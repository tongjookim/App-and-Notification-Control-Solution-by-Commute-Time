package com.swifthive.focusshift.ui.status

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.ModeReason
import com.swifthive.focusshift.domain.model.OverrideMode
import com.swifthive.focusshift.ui.common.labelKo
import com.swifthive.focusshift.ui.common.reasonKo

@Composable
fun StatusScreen(viewModel: StatusViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val checker = viewModel.permissionChecker
    LifecycleResumeEffect(Unit) { viewModel.refresh(); onPauseOrDispose { } }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refresh()
    }
    fun open(intent: Intent?) {
        if (intent == null) return
        try { context.startActivity(intent) } catch (_: ActivityNotFoundException) {
            context.startActivity(checker.appDetailsIntent())
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // ---- 현재 모드 ----
        val mode = state.mode
        val personal = mode?.mode == AppMode.PERSONAL
        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (personal) MaterialTheme.colorScheme.tertiaryContainer
                else MaterialTheme.colorScheme.primaryContainer,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (personal) Icons.Outlined.NightsStay else Icons.Outlined.WorkOutline, null, Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(mode?.mode?.labelKo() ?: "확인 중…", style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.padding(4.dp))
                Text(mode?.reasonKo() ?: "", style = MaterialTheme.typography.bodyMedium)
                if (personal) Text("대상 소셜미디어 앱의 알림을 보류하고 실행을 막습니다.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }

        // ---- 수동 오버라이드 ----
        SectionCard("수동 전환") {
            val overriding = mode?.reason == ModeReason.OVERRIDE
            Text("긴급 업무 대응 등으로 잠시 모드를 바꿉니다. 다음 일정 전환 시각에 자동으로 풀립니다.",
                style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { viewModel.setOverride(OverrideMode.FORCE_WORK, 60 * 60 * 1000L) },
                    label = { Text("1시간 근무 모드") })
                AssistChip(onClick = { viewModel.setOverride(OverrideMode.FORCE_WORK) },
                    label = { Text("다음 전환까지 근무 모드") })
                AssistChip(onClick = { viewModel.setOverride(OverrideMode.FORCE_PERSONAL) },
                    label = { Text("지금부터 일상 모드") })
                if (overriding) AssistChip(onClick = { viewModel.setOverride(OverrideMode.NONE) },
                    label = { Text("일정대로 돌아가기") })
            }
            Text("※ 이미 보류된 알림은 정해진 보류 시간이 끝나야 다시 나타납니다(안드로이드 제약).",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // ---- 제어 스위치 ----
        SectionCard("제어 방식") {
            SwitchRow("시간대 제어 사용", "끄면 아무것도 막지 않습니다", state.settings.controlEnabled,
                viewModel::setControlEnabled)
            HorizontalDivider()
            SwitchRow("방식 B · 실행 감지 후 차단 화면", "기존 홈 화면을 유지합니다 (사용 기록 접근 필요)",
                state.settings.launchBlockEnabled, viewModel::setLaunchBlockEnabled)
            HorizontalDivider()
            SwitchRow("방식 A · 커스텀 런처", "일상 모드에서 대상 앱을 앱 목록에서 숨깁니다",
                state.settings.launcherEnabled, viewModel::setLauncherEnabled)
            if (state.settings.launcherEnabled) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.isDefaultHome) "현재 기본 홈 앱으로 지정됨" else "아직 기본 홈 앱이 아닙니다",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { open(Intent(Settings.ACTION_HOME_SETTINGS)) }) { Text("홈 앱 선택") }
                }
            }
        }

        // ---- 권한 온보딩 ----
        SectionCard("권한 설정") {
            Text("아래 권한은 팝업이 아니라 시스템 설정 화면에서 직접 켜야 합니다.",
                style = MaterialTheme.typography.bodySmall)
            PermissionRow("알림 접근", "소셜미디어 알림을 보류·숨기기 위해 필요합니다 (필수)",
                state.permissions.notificationListener) { open(checker.notificationListenerSettingsIntent()) }
            PermissionRow("사용 기록 접근", "일상 시간대에 대상 앱 실행을 감지합니다 (방식 B)",
                state.permissions.usageAccess) { open(checker.usageAccessSettingsIntent()) }
            if (Build.VERSION.SDK_INT >= 33) PermissionRow("알림 표시", "출·퇴근 모드 전환을 알려 드립니다 (선택)",
                state.permissions.postNotifications) { notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
            if (Build.VERSION.SDK_INT >= 31) PermissionRow("정확한 알람", "정시에 모드 전환 안내를 보냅니다 (선택)",
                state.permissions.exactAlarm) { open(checker.exactAlarmSettingsIntent()) }
            PermissionRow("배터리 최적화 예외", "일부 제조사 기기에서 서비스가 멈추지 않게 합니다 (권장)",
                state.permissions.ignoringBatteryOptimizations) { open(checker.batteryOptimizationSettingsIntent()) }
            if (Build.VERSION.SDK_INT >= 33 && !state.permissions.notificationListener) {
                Text("알림 접근 스위치가 회색으로 막혀 있다면: 앱 정보 → 오른쪽 위 메뉴 → '제한된 설정 허용' 후 다시 시도하세요 (스토어 외 설치 시).",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { open(checker.appDetailsIntent()) }) { Text("앱 정보 열기") }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun PermissionRow(title: String, why: String, granted: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(
            if (granted) Icons.Filled.CheckCircle else Icons.Outlined.ErrorOutline, null,
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onClick) { Text(if (granted) "변경" else "설정") }
    }
}
