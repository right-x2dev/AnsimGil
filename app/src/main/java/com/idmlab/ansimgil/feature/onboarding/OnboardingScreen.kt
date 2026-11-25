package com.idmlab.ansimgil.feature.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.data.StartMode
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SecondaryButton
import kotlinx.coroutines.launch

/** 첫 실행 안내. 어느 쪽으로 시작해도 권한을 요구하지 않는다. */
@Composable
fun OnboardingScreen(onStarted: () -> Unit) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    ScreenColumn(title = "안심길") {
        Text(
            "평소 부담되는 길을 직접 등록하고, 다음 외출에서 피해 가거나 미리 안내를 받아요.",
            style = MaterialTheme.typography.bodyLarge,
        )
        InfoCard {
            Text("• 부담되는 구간은 내가 정해요", style = MaterialTheme.typography.bodyLarge)
            Text("• 운전 기록은 내 평소 기록과 비교해요", style = MaterialTheme.typography.bodyLarge)
            Text("• 가족에게 무엇을 알릴지는 내가 골라요", style = MaterialTheme.typography.bodyLarge)
        }
        BigButton("예시로 둘러보기", onClick = {
            scope.launch {
                container.settingsRepository.setStartMode(StartMode.DEMO)
                onStarted()
            }
        })
        SecondaryButton("내 기록으로 시작", onClick = {
            scope.launch {
                container.settingsRepository.setStartMode(StartMode.OWN)
                onStarted()
            }
        })
        Text(
            "실제 지도와 위치를 연결하기 전까지는 예시 도로에서 연습할 수 있어요.",
            style = MaterialTheme.typography.bodyMedium,
            color = AnsimColors.TextSub,
        )
    }
}
