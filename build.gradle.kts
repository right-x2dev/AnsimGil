// 최상위 빌드 파일. 버전은 gradle/libs.versions.toml에서만 관리한다.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
