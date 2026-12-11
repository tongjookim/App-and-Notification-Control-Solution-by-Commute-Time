package com.swifthive.focusshift.ui.common

import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.swifthive.focusshift.domain.model.AppMode
import com.swifthive.focusshift.domain.model.ModeReason
import com.swifthive.focusshift.domain.model.ModeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun minutesToText(minutes: Int): String = "%02d:%02d".format(minutes / 60, minutes % 60)

/** 오늘이면 "18:00", 다른 날이면 "12/13(토) 09:00". */
fun formatTime(epochMillis: Long): String {
    val zone = ZoneId.systemDefault()
    val dt = Instant.ofEpochMilli(epochMillis).atZone(zone)
    return if (dt.toLocalDate() == LocalDate.now(zone)) dt.format(DateTimeFormatter.ofPattern("HH:mm"))
    else dt.format(DateTimeFormatter.ofPattern("M/d(E) HH:mm", Locale.KOREAN))
}

fun DayOfWeek.shortKo(): String = when (this) {
    DayOfWeek.MONDAY -> "월"; DayOfWeek.TUESDAY -> "화"; DayOfWeek.WEDNESDAY -> "수"
    DayOfWeek.THURSDAY -> "목"; DayOfWeek.FRIDAY -> "금"; DayOfWeek.SATURDAY -> "토"; DayOfWeek.SUNDAY -> "일"
}

fun AppMode.labelKo(): String = if (this == AppMode.WORK) "근무 모드" else "일상 모드"

fun ModeState.reasonKo(): String = when (reason) {
    ModeReason.DISABLED -> "제어가 꺼져 있어 항상 근무 모드처럼 동작합니다"
    ModeReason.OVERRIDE -> "수동 전환 중" + (nextTransitionEpochMillis?.let { " · ${formatTime(it)}에 자동 해제" } ?: "")
    ModeReason.SCHEDULE_WORK -> "근무 시간" + (nextTransitionEpochMillis?.let { " · ${formatTime(it)} 퇴근" } ?: "")
    ModeReason.SCHEDULE_OFF_HOURS -> "퇴근 후" + (nextTransitionEpochMillis?.let { " · ${formatTime(it)} 출근" } ?: "")
    ModeReason.DAY_OFF -> "휴무일" + (nextTransitionEpochMillis?.let { " · ${formatTime(it)} 출근" } ?: "")
}

/** 설치 앱 아이콘. 백그라운드에서 비트맵으로 변환하고, 실패하면 기본 아이콘. */
@Composable
fun AppIcon(packageName: String, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            try {
                context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap()
            } catch (_: PackageManager.NameNotFoundException) { null }
        }
    }
    val b = bitmap
    if (b != null) Image(b, contentDescription = null, modifier = modifier.size(size))
    else Icon(Icons.Outlined.Apps, contentDescription = null, modifier = modifier.size(size))
}
