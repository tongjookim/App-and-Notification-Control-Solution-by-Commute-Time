package com.swifthive.focusshift.system

import javax.inject.Inject
import javax.inject.Singleton

/**
 * 차단 화면에서 '잠깐만 열기'를 누른 앱의 일시 허용 목록. 프로세스 메모리에만 둔다
 * (재시작 시 사라지는 편이 '잠깐' 의미에 맞다).
 */
@Singleton
class LaunchGate @Inject constructor() {
    private val allowedUntil = mutableMapOf<String, Long>()

    @Synchronized
    fun allow(packageName: String, durationMillis: Long, nowMillis: Long = System.currentTimeMillis()) {
        allowedUntil[packageName] = nowMillis + durationMillis
    }

    @Synchronized
    fun isAllowed(packageName: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val until = allowedUntil[packageName] ?: return false
        if (nowMillis >= until) { allowedUntil.remove(packageName); return false }
        return true
    }

    @Synchronized
    fun clear() = allowedUntil.clear()
}
