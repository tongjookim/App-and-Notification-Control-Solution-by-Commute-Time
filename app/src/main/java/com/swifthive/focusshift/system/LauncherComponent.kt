package com.swifthive.focusshift.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.swifthive.focusshift.ui.launcher.LauncherActivity

/**
 * 방식 A(커스텀 런처). HOME 인텐트 필터를 가진 LauncherActivity 는 기본적으로 꺼져 있어서,
 * 사용자가 켜기 전에는 홈 앱 선택지에 나타나지 않는다. 켠 뒤 홈 앱 지정은 표준 설정 화면에서 사용자가 직접 한다.
 */
object LauncherComponent {
    fun setEnabled(context: Context, enabled: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, LauncherActivity::class.java),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            PackageManager.DONT_KILL_APP,
        )
    }

    fun isDefaultHome(context: Context): Boolean {
        val intent = android.content.Intent(android.content.Intent.ACTION_MAIN)
            .addCategory(android.content.Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }
}
