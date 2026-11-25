package com.idmlab.ansimgil.feature.benefits

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.data.SettingsRepository
import com.idmlab.ansimgil.domain.BenefitExample
import com.idmlab.ansimgil.domain.DataOrigin
import com.idmlab.ansimgil.domain.ParkingExamples
import com.idmlab.ansimgil.domain.PartnerIdeas
import com.idmlab.ansimgil.domain.PledgeChecker
import com.idmlab.ansimgil.domain.PledgeSettings
import com.idmlab.ansimgil.domain.PledgeType
import com.idmlab.ansimgil.domain.StoreExamples
import com.idmlab.ansimgil.domain.SubscriptionPlan
import com.idmlab.ansimgil.domain.formatWon
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.OriginTag
import com.idmlab.ansimgil.ui.RadioRow
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SectionTitle
import com.idmlab.ansimgil.ui.SwitchRow
import kotlinx.coroutines.launch

/** 자율 운전 약속(F11). 스스로 정한 약속이며 법적 조건부 면허가 아니다. */
@Composable
fun PledgesScreen(onBack: () -> Unit) {
    val container = appContainer()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val trips by container.tripRepository.trips.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val pledges = settings?.pledges ?: PledgeSettings()
    val hasMeasured = trips.any { it.origin == DataOrigin.MEASURED }

    ScreenColumn(title = "운전 약속", onBack = onBack) {
        Text("스스로 정하는 약속이에요. 면허 조건이 아니고, 언제든 바꿀 수 있어요.", style = MaterialTheme.typography.bodyLarge)
        PledgeType.entries.forEach { type ->
            InfoCard {
                SwitchRow(
                    title = type.title,
                    checked = type in pledges.enabled,
                    onCheckedChange = { on -> scope.launch { container.settingsRepository.setPledge(type, on) } },
                    description = type.description,
                )
                if (type == PledgeType.NEAR_HOME && type in pledges.enabled) {
                    Text("집에서 반경", style = MaterialTheme.typography.bodyLarge)
                    SettingsRepository.PLEDGE_RADII.forEach { km ->
                        RadioRow("${km}km 안", selected = pledges.radiusKm == km, onSelect = {
                            scope.launch { container.settingsRepository.setPledgeRadius(km) }
                        })
                    }
                }
                if (type in pledges.enabled) {
                    val status = PledgeChecker.status(type, hasMeasured, hasLocationPermission = false)
                    val why = when {
                        !hasMeasured -> "실제 운전 기록이 생기면 확인해요. 모의주행으로는 확인하지 않아요."
                        type == PledgeType.NEAR_HOME -> "위치 권한이 없어 확인하지 않아요."
                        else -> ""
                    }
                    Text("${status.label} · $why", style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
                }
            }
        }
    }
}

/** 구독 안내(F12). 가격과 제공 기능만 보여주며 결제·자동 갱신은 하지 않는다. */
@Composable
fun SubscriptionScreen(onBack: () -> Unit) {
    var tried by remember { mutableStateOf(false) }
    ScreenColumn(title = "요금제 안내", onBack = onBack) {
        InfoCard {
            Text("처음 ${SubscriptionPlan.FREE_MONTHS}개월 무료", style = MaterialTheme.typography.titleLarge)
            Text("이후 월 ${formatWon(SubscriptionPlan.MONTHLY_PRICE_WON)} (출시 전 구상 가격)", style = MaterialTheme.typography.titleMedium)
            SubscriptionPlan.features.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) }
        }
        SectionTitle("구독 화면 예시")
        InfoCard(container = AnsimColors.SurfaceAlt) {
            OriginTag("예시 화면 · 결제되지 않아요")
            Text("안심길 구독", style = MaterialTheme.typography.titleLarge)
            Text("${SubscriptionPlan.FREE_MONTHS}개월 무료 체험 후 월 ${formatWon(SubscriptionPlan.MONTHLY_PRICE_WON)}", style = MaterialTheme.typography.bodyLarge)
            BigButton("무료로 시작하기 (예시)", onClick = { tried = true })
            if (tried) {
                Text("예시 화면이라 가입이나 결제가 진행되지 않아요.", style = MaterialTheme.typography.bodyLarge, color = AnsimColors.Caution)
            }
        }
        Text("실제 구독은 출시 단계에서 앱 마켓 결제로 따로 준비할 예정이에요.", style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
    }
}

/** 안심 노력 할인 구상(F13). 예시 배점·점수이며 보험 가입·할인 확정이 아니다. */
@Composable
fun BenefitsScreen(onBack: () -> Unit) {
    val ex = BenefitExample.DEMO
    ScreenColumn(title = "안심 노력 혜택 구상", onBack = onBack) {
        Text("운전 실력 점수가 아니라 안전을 위해 스스로 선택한 행동을 보상하는 구상이에요.", style = MaterialTheme.typography.bodyLarge)
        InfoCard {
            OriginTag("예시 점수 · 실제 기록으로 계산하지 않았어요")
            Row(Modifier.fillMaxWidth()) {
                Text("항목", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text("배점", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                Text("예시", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
            }
            HorizontalDivider()
            ex.items.forEach { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .semantics { stateDescription = "배점 ${item.maxPoints}점 중 예시 ${item.examplePoints}점" },
                ) {
                    Text(item.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text("${item.maxPoints}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                    Text("${item.examplePoints}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                }
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth()) {
                Text("합계", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${ex.maxTotal}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
                Text("${ex.exampleTotal}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(52.dp), textAlign = TextAlign.End)
            }
            Text(
                "사업안의 예시 기준은 ${BenefitExample.EXAMPLE_THRESHOLD}점이에요. 이 예시는 ${if (ex.meetsExampleThreshold()) "기준을 넘어요" else "기준에 못 미쳐요"}. 할인이 정해진 것은 아니에요.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("휴대폰 미사용 항목은 이 앱 화면을 만졌는지만 볼 수 있어요.", style = MaterialTheme.typography.bodySmall, color = AnsimColors.TextSub)
        }
        SectionTitle("제휴 구상")
        PartnerIdeas.all.forEach { idea ->
            InfoCard {
                Text(idea.title, style = MaterialTheme.typography.titleMedium)
                Text(idea.description, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text("보험 상품과 할인 조건은 실제 제휴 때 정해요. 이 앱에서 가입·신청·적립은 하지 않아요.",
            style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
    }
}

/** 쉬운 주차장 예시(F14). 확인되지 않은 조건은 '정보 없음'. */
@Composable
fun ParkingScreen(onBack: () -> Unit) {
    fun yn(v: Boolean?) = when (v) {
        true -> "가능"
        false -> "어려움"
        null -> "정보 없음"
    }
    ScreenColumn(title = "쉬운 주차장 (예시)", onBack = onBack) {
        OriginTag("직접 적은 예시 자료 · 빈자리·실제 구조를 확인하지 않아요")
        ParkingExamples.all.forEach { p ->
            InfoCard {
                Text(p.name, style = MaterialTheme.typography.titleMedium)
                Text("진입로·통로 폭: ${p.entranceWidth ?: "정보 없음"}", style = MaterialTheme.typography.bodyLarge)
                Text("회전 공간: ${p.turningSpace ?: "정보 없음"}", style = MaterialTheme.typography.bodyLarge)
                Text("후진 부담: ${p.reversingBurden ?: "정보 없음"}", style = MaterialTheme.typography.bodyLarge)
                Text("도보 거리: ${p.walkMinutes?.let { "약 ${it}분" } ?: "정보 없음"}", style = MaterialTheme.typography.bodyLarge)
                Text("앞으로 들어가 주차: ${yn(p.frontParkingAllowed)}", style = MaterialTheme.typography.bodyLarge)
                Text("앞으로 나가기(전진 출차): ${yn(p.forwardExitPossible)}", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** 안전용품·이동 크레딧 소개(F15). 주문·결제·배송지 수집·환급 없음. */
@Composable
fun StoreScreen(onBack: () -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    ScreenColumn(title = "안전용품·이동 지원", onBack = onBack) {
        SectionTitle("안전용품 (예시)")
        Text("상품 소개만 있어요. 주문과 결제는 하지 않아요.", style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
        StoreExamples.products.forEach { item ->
            InfoCard {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                Text(item.examplePriceWon?.let { "예시 가격 ${formatWon(it)}" } ?: "가격 정보 없음",
                    style = MaterialTheme.typography.bodyLarge)
                if (open == item.name) {
                    Text(item.description, style = MaterialTheme.typography.bodyLarge)
                }
                TextButton(onClick = { open = if (open == item.name) null else item.name }) {
                    Text(if (open == item.name) "설명 닫기" else "설명 보기", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        SectionTitle("이동 크레딧 구상")
        InfoCard {
            Text("운전을 줄이거나 면허를 반납한 뒤에도 이동을 이어갈 수 있도록 돕는 구상이에요.", style = MaterialTheme.typography.bodyLarge)
            Text("보험·이동 서비스와 제휴한 뒤에 정해지며, 지금은 적립·환급·사용이 되지 않아요.",
                style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
        }
    }
}
