package com.idmlab.ansimgil.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.idmlab.ansimgil.ui.AnsimGilTheme

class MainActivity : ComponentActivity() {

    private val container: AppContainer
        get() = (application as AnsimGilApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container.audioService.ensureReady()
        setContent {
            AnsimGilTheme {
                AnsimGilRoot(container)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // 홈 이동·화면 잠금·전화 화면 전환 시 모의주행을 일시정지한다. 복귀 후 사용자가 재개한다.
        container.tripController.onAppBackground()
        container.audioService.stopAll()
    }

    override fun onDestroy() {
        if (isFinishing && !isChangingConfigurations) {
            container.tripController.clear()
            container.audioService.shutdown()
        }
        super.onDestroy()
    }
}
