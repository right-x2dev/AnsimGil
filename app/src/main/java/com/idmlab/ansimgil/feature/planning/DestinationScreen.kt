package com.idmlab.ansimgil.feature.planning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.idmlab.ansimgil.app.appContainer
import com.idmlab.ansimgil.data.SaveResult
import com.idmlab.ansimgil.domain.DemoScenario
import com.idmlab.ansimgil.domain.Place
import com.idmlab.ansimgil.ui.AnsimColors
import com.idmlab.ansimgil.ui.BigButton
import com.idmlab.ansimgil.ui.InfoCard
import com.idmlab.ansimgil.ui.OriginTag
import com.idmlab.ansimgil.ui.RadioRow
import com.idmlab.ansimgil.ui.ScreenColumn
import com.idmlab.ansimgil.ui.SecondaryButton
import com.idmlab.ansimgil.ui.SectionTitle
import kotlinx.coroutines.launch

private const val FAVORITE_NAME_MAX = 20

@Composable
fun DestinationScreen(onBack: () -> Unit, onCompare: () -> Unit) {
    val container = appContainer()
    val favorites by container.favoriteRepository.favorites.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var newName by rememberSaveable { mutableStateOf("") }
    var newTarget by rememberSaveable { mutableStateOf(DemoScenario.HOSPITAL.id) }
    var nameError by remember { mutableStateOf<String?>(null) }

    fun go(place: Place, label: String) {
        if (place.id == DemoScenario.HOSPITAL.id) {
            container.planning.chooseDestination(place, label)
            onCompare()
        } else {
            message = "$label 은(는) 아직 예시 경로가 없어요. 예시 병원으로 연습해 보세요."
        }
    }

    ScreenColumn(title = "어디로 갈까요?", onBack = onBack) {
        OriginTag("예시 장소 · 실제 검색은 준비 중")
        DemoScenario.places.forEach { place ->
            BigButton(place.name, onClick = { go(place, place.name) })
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = AnsimColors.Caution) }

        SectionTitle("내가 이름 붙인 곳")
        if (favorites.isEmpty()) {
            Text("자주 가는 곳에 이름을 붙여 저장할 수 있어요.", style = MaterialTheme.typography.bodyLarge)
        }
        favorites.forEach { fav ->
            val target = DemoScenario.place(fav.targetPlaceId)
            InfoCard {
                Text(fav.name, style = MaterialTheme.typography.titleMedium)
                Text("위치: ${target?.name ?: "정보 없음"}", style = MaterialTheme.typography.bodyMedium, color = AnsimColors.TextSub)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (target != null) {
                        TextButton(onClick = { go(target, fav.name) }) { Text("여기로 가기", style = MaterialTheme.typography.labelLarge) }
                    }
                    TextButton(onClick = { scope.launch { container.favoriteRepository.delete(fav.id) } }) {
                        Text("삭제", style = MaterialTheme.typography.labelLarge, color = AnsimColors.Error)
                    }
                }
            }
        }

        SectionTitle("새 이름 저장")
        OutlinedTextField(
            value = newName,
            onValueChange = { if (it.length <= FAVORITE_NAME_MAX) newName = it },
            label = { Text("이름 (예: 단골 내과)") },
            isError = nameError != null,
            supportingText = { Text(nameError ?: "${newName.length}/$FAVORITE_NAME_MAX") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth(),
        )
        Text("어느 장소인가요?", style = MaterialTheme.typography.bodyLarge)
        DemoScenario.places.forEach { p ->
            RadioRow(p.name, selected = newTarget == p.id, onSelect = { newTarget = p.id })
        }
        SecondaryButton("이름 저장", onClick = {
            if (newName.isBlank()) {
                nameError = "이름을 입력해 주세요"
                return@SecondaryButton
            }
            nameError = null
            scope.launch {
                when (val r = container.favoriteRepository.add(newName, newTarget, container.clock.now())) {
                    SaveResult.Saved -> {
                        message = "'${newName.trim()}'을(를) 저장했어요"
                        newName = ""
                    }
                    is SaveResult.Failed -> message = r.message
                }
            }
        })
    }
}
