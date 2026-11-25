package com.idmlab.ansimgil.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.data.SettingsRepository
import com.idmlab.ansimgil.data.StartMode
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.ConfirmDialog
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.RadioRow
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SecondaryButton
import com.idmlab.ansimgil.ui.SectionTitle
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit, onDeletedAll: () -> Unit) {
    val container = appContainer()
    val context = LocalContext.current
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val ttsReady by container.audioService.ttsKoreanReady.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirmDemo by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    ScreenColumn(title = "설정", onBack = onBack) {
        message?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = AnsimColors.Primary) }

        SectionTitle("모의주행 재생 속도")
        SettingsRepository.ALLOWED_SPEEDS.forEach { sp ->
            val label = when (sp) {
                1 -> "1배 (실제 시간)"
                10 -> "10배 (기본)"
                else -> "30배 (짧은 시연)"
            }
            RadioRow(label, selected = settings?.playbackSpeed == sp, onSelect = {
                scope.launch {
                    container.settingsRepository.setPlaybackSpeed(sp)
                    container.tripController.setSpeed(sp)
                }
            })
        }

        SectionTitle("음성")
        InfoCard {
            Text(
                if (ttsReady) "기본 음성: 이 휴대폰의 한국어 음성" else "기본 음성: 앱에 들어 있는 음성(휴대폰 한국어 음성 없음)",
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        SectionTitle("권한 상태")
        InfoCard {
            Text("마이크: ${if (micGranted) "허용됨" else "허용 안 됨"} (가족 음성 녹음에만 사용)", style = MaterialTheme.typography.bodyLarge)
            Text("위치: 사용하지 않음 (실제 위치 연결 전)", style = MaterialTheme.typography.bodyLarge)
            SecondaryButton("앱 권한 설정 열기", onClick = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            })
        }

        SectionTitle("사용 방식")
        Text(
            when (settings?.startMode) {
                StartMode.DEMO -> "예시로 둘러보기"
                StartMode.OWN -> "내 기록으로 시작"
                null -> "정하지 않음"
            },
            style = MaterialTheme.typography.bodyLarge,
        )

        SectionTitle("초기화")
        SecondaryButton("시연 초기화", onClick = { confirmDemo = true })
        Text("예시 도로에 등록한 구간, 모의주행 기록, 이름 붙인 장소, 공유 설정을 처음 상태로 되돌려요. 녹음한 음성은 남겨요.",
            style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
        SecondaryButton("모든 자료 삭제", onClick = { confirmAll = true })
        Text("기록·설정·녹음 파일을 모두 지우고 처음 화면으로 돌아가요.",
            style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
    }

    if (confirmDemo) {
        ConfirmDialog(
            title = "시연 초기화",
            message = "예시 구간·모의주행 기록·공유 설정을 처음 상태로 되돌릴까요? 녹음한 음성은 남아요.",
            confirmText = "초기화",
            onConfirm = {
                confirmDemo = false
                scope.launch {
                    container.resetDemo()
                    message = "시연 자료를 처음 상태로 되돌렸어요"
                }
            },
            onDismiss = { confirmDemo = false },
        )
    }
    if (confirmAll) {
        ConfirmDialog(
            title = "모든 자료 삭제",
            message = "기록, 설정, 녹음 파일을 모두 지울까요? 되돌릴 수 없어요.",
            confirmText = "모두 삭제",
            onConfirm = {
                confirmAll = false
                scope.launch {
                    container.deleteEverything()
                    onDeletedAll()
                }
            },
            onDismiss = { confirmAll = false },
        )
    }
}
