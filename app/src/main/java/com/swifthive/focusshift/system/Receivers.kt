package com.swifthive.focusshift.system

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 출·퇴근 정시 알람. */
@AndroidEntryPoint
class ModeAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var modeSync: ModeSync

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val pending = goAsync()
        receiverScope.launch {
            try { modeSync.sync() } finally { pending.finish() }
        }
    }

    companion object { const val ACTION = "com.swifthive.focusshift.action.MODE_ALARM" }
}

/** 재부팅·시간/시간대 변경·앱 업데이트·정확 알람 권한 변경 후 모드 정합성 보정. */
@AndroidEntryPoint
class SystemEventReceiver : BroadcastReceiver() {
    @Inject lateinit var modeSync: ModeSync

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                val pending = goAsync()
                receiverScope.launch {
                    // 시계가 바뀐 직후라 '전환 안내'가 오발송될 수 있어 안내 없이 상태만 맞춘다.
                    try { modeSync.sync(announce = false) } finally { pending.finish() }
                }
                ModeSyncWorker.enqueuePeriodic(context)
            }
        }
    }
}

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
