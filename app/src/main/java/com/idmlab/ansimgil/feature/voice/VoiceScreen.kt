package com.idmlab.ansimgil.feature.voice

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.domain.PhraseId
import com.idmlab.ansimgil.domain.TripState
import com.idmlab.ansimgil.service.audio.VoiceRecorder
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.AnsimDimens
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.ConfirmDialog
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SecondaryButton
import com.idmlab.ansimgil.ui.SectionTitle
import com.idmlab.ansimgil.ui.SwitchRow
import java.time.format.DateTimeFormatter
import java.util.Locale

private val consentFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy년 M월 d일 a h:mm", Locale.KOREAN)

@Composable
fun VoiceScreen(onBack: () -> Unit) {
    val container = appContainer()
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val vm: VoiceViewModel = viewModel(factory = viewModelFactory { initializer { VoiceViewModel(container, app) } })
    val clips by vm.clips.collectAsStateWithLifecycle()
    val recording by vm.recording.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val trip by container.tripController.snapshot.collectAsStateWithLifecycle()
    val ttsReady by container.audioService.ttsKoreanReady.collectAsStateWithLifecycle()

    var pendingPhrase by rememberSaveable { mutableStateOf<String?>(null) }
    var micDenied by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<PhraseId?>(null) }
    var confirmWithdraw by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val p = pendingPhrase?.let { name -> PhraseId.entries.firstOrNull { it.name == name } }
        pendingPhrase = null
        if (granted && p != null) vm.startRecording(p) else micDenied = true
    }

    fun onRecord(p: PhraseId) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        when {
            granted -> vm.startRecording(p)
            micDenied -> Unit // 거절한 뒤에는 다시 묻지 않고 설정 이동만 안내한다.
            else -> {
                pendingPhrase = p.name
                launcher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    ScreenColumn(title = "음성 관리", onBack = onBack) {
        if (trip.state == TripState.RUNNING) {
            Text("정차 후 이용해 주세요", style = MaterialTheme.typography.titleLarge, color = AnsimColors.Caution)
            SecondaryButton("돌아가기", onClick = onBack)
            return@ScreenColumn
        }

        InfoCard {
            Text("기본 음성", style = MaterialTheme.typography.titleMedium)
            Text(
                if (ttsReady) "이 휴대폰의 한국어 음성으로 안내해요."
                else "이 휴대폰에서 한국어 음성을 쓸 수 없어 앱에 들어 있는 음성으로 안내해요.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        message?.let {
            InfoCard(container = AnsimColors.PrimaryContainer) {
                Text(it, style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = vm::clearMessage) { Text("확인", style = MaterialTheme.typography.labelLarge) }
            }
        }
        if (micDenied) {
            InfoCard(container = AnsimColors.CautionContainer) {
                Text("마이크를 허용하지 않아 녹음할 수 없어요. 안내는 기본 음성으로 계속돼요.", style = MaterialTheme.typography.bodyLarge)
                SecondaryButton("설정에서 마이크 허용하기", onClick = {
                    val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    context.startActivity(i)
                    micDenied = false
                })
            }
        }

        val consent = settings?.voiceConsent
        SectionTitle("가족 음성")
        if (consent == null) {
            ConsentForm(onAgree = vm::giveConsent)
            return@ScreenColumn
        }
        Text(
            "녹음하는 분: ${consent.recorderName} · 동의 ${consent.consentedAt.atZone(container.clock.zone).format(consentFormat)}",
            style = MaterialTheme.typography.bodyMedium,
            color = AnsimColors.TextSub,
        )
        Text("가족 음성은 주의 구간 바로 앞(200m) 안내에 쓰여요. 구간마다 쓸지 말지는 구간 편집에서 골라요.",
            style = MaterialTheme.typography.bodyMedium)

        PhraseId.entries.filter { it.recordable }.forEach { p ->
            val clip = clips[p]
            val isRecording = recording?.phraseId == p
            InfoCard {
                Text("“${p.text}”", style = MaterialTheme.typography.titleMedium)
                val status = when {
                    isRecording -> {
                        val sec = (recording?.elapsedMs ?: 0L) / 1000
                        "녹음 중 ${sec}초 / 최대 ${VoiceRecorder.MAX_DURATION_MS / 1000}초"
                    }
                    clip == null -> "녹음 없음 · 기본 음성으로 안내해요"
                    !clip.fileExists -> "녹음 파일이 없어요 · 기본 음성으로 안내해요"
                    clip.enabled -> "녹음 ${clip.durationMs / 1000}초 · 가족 음성 사용 중"
                    else -> "녹음 ${clip.durationMs / 1000}초 · 사용 안 함"
                }
                Text(status, style = MaterialTheme.typography.bodyMedium, color = if (isRecording) AnsimColors.Caution else AnsimColors.TextSub)
                if (isRecording) {
                    BigButton("녹음 끝내기", onClick = vm::stopRecording)
                } else {
                    SecondaryButton(
                        if (clip == null) "녹음하기" else "다시 녹음하기",
                        onClick = { onRecord(p) },
                        enabled = recording == null && !micDenied,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.playDefault(p) }, enabled = recording == null, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
                            Text("기본 음성 듣기", style = MaterialTheme.typography.labelLarge)
                        }
                        if (clip?.fileExists == true) {
                            TextButton(onClick = { vm.playFamily(p) }, enabled = recording == null, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
                                Text("가족 음성 듣기", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (clip != null) {
                        SwitchRow("이 녹음 사용하기", clip.enabled, { vm.setEnabled(p, it) }, enabled = clip.fileExists)
                        TextButton(onClick = { confirmDelete = p }, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
                            Text("녹음 삭제", style = MaterialTheme.typography.labelLarge, color = AnsimColors.Error)
                        }
                    }
                }
            }
        }
        TextButton(onClick = { confirmWithdraw = true }, modifier = Modifier.heightIn(min = AnsimDimens.MinTouch)) {
            Text("동의 철회하고 녹음 모두 지우기", style = MaterialTheme.typography.labelLarge, color = AnsimColors.Error)
        }
    }

    confirmDelete?.let { p ->
        ConfirmDialog(
            title = "녹음 삭제",
            message = "“${p.text}”\n이 문구의 가족 녹음을 지울까요? 이후에는 기본 음성으로 안내해요.",
            confirmText = "삭제",
            onConfirm = {
                confirmDelete = null
                vm.delete(p)
            },
            onDismiss = { confirmDelete = null },
        )
    }
    if (confirmWithdraw) {
        ConfirmDialog(
            title = "동의 철회",
            message = "녹음 동의를 철회하고 이 휴대폰에 저장된 가족 녹음을 모두 지울까요?",
            confirmText = "모두 지우기",
            onConfirm = {
                confirmWithdraw = false
                vm.withdrawConsent()
            },
            onDismiss = { confirmWithdraw = false },
        )
    }
}

/** 녹음 당사자가 문구와 사용 목적을 읽고 동의하는 화면. 본인 확인이나 법적 인증 기능은 아니다. */
@Composable
private fun ConsentForm(onAgree: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var agreed by rememberSaveable { mutableStateOf(false) }
    InfoCard {
        Text("녹음하기 전에 녹음하는 분이 직접 읽어 주세요", style = MaterialTheme.typography.titleMedium)
        Text("• 정해진 안내 문구만 녹음해요.", style = MaterialTheme.typography.bodyLarge)
        Text("• 녹음은 이 휴대폰 안에만 저장되고 밖으로 보내지 않아요.", style = MaterialTheme.typography.bodyLarge)
        Text("• 주의 구간 안내 음성으로만 사용해요.", style = MaterialTheme.typography.bodyLarge)
        Text("• 언제든 지우거나 사용을 멈출 수 있어요.", style = MaterialTheme.typography.bodyLarge)
        Text("이 동의 기록은 본인 확인이나 법적 인증이 아니에요.", style = MaterialTheme.typography.bodySmall, color = AnsimColors.TextSub)
    }
    OutlinedTextField(
        value = name,
        onValueChange = { if (it.length <= 20) name = it },
        label = { Text("녹음하는 분 (예: 큰딸)") },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AnsimDimens.MinTouch)
            .toggleable(value = agreed, role = Role.Checkbox, onValueChange = { agreed = it }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = agreed, onCheckedChange = null)
        Text("위 내용을 읽고 동의해요", style = MaterialTheme.typography.bodyLarge)
    }
    BigButton("동의하고 녹음 시작하기", onClick = { onAgree(name.ifBlank { "가족" }) }, enabled = agreed)
}
