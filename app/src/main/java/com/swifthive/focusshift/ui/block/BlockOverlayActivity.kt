package com.swifthive.focusshift.ui.block

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.swifthive.focusshift.system.LaunchGate
import com.swifthive.focusshift.ui.common.AppIcon
import com.swifthive.focusshift.ui.common.formatTime
import com.swifthive.focusshift.ui.theme.FocusShiftTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** 일상 시간대에 대상 앱 진입을 감지했을 때 띄우는 전환/차단 화면. */
@AndroidEntryPoint
class BlockOverlayActivity : ComponentActivity() {
    @Inject lateinit var launchGate: LaunchGate

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        render(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render(intent)
    }

    private fun render(intent: Intent) {
        val pkg = intent.getStringExtra(EXTRA_PACKAGE) ?: run { finish(); return }
        val label = intent.getStringExtra(EXTRA_LABEL) ?: pkg
        val nextWork = intent.getLongExtra(EXTRA_NEXT_WORK, -1L).takeIf { it > 0 }
        setContent {
            FocusShiftTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    Column(
                        Modifier.fillMaxSize().padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(Icons.Outlined.NightsStay, null, Modifier.height(48.dp), tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.height(16.dp))
                        Text("지금은 일상 시간입니다", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        AppIcon(pkg, size = 56.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "$label 은(는) 근무 시간에 쓰도록 설정되어 있어요." +
                                (nextWork?.let { "\n다음 출근: ${formatTime(it)}" } ?: ""),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge,
                        )
                        Spacer(Modifier.height(32.dp))
                        Button(onClick = ::goHome, modifier = Modifier.fillMaxWidth()) { Text("홈으로 돌아가기") }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { allowTemporarily(pkg) }, modifier = Modifier.fillMaxWidth()) {
                            Text("5분만 사용하기")
                        }
                    }
                }
            }
        }
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun allowTemporarily(pkg: String) {
        launchGate.allow(pkg, TEMP_ALLOW_MILLIS)
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE = "extra_package"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_NEXT_WORK = "extra_next_work"
        private const val TEMP_ALLOW_MILLIS = 5L * 60 * 1000
    }
}
