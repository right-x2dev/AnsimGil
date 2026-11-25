# 안심길 — Claude 작업 규칙

기준 명세: `docs/안드로이드앱_개발명세서_Claude용.md`. 진행 상황: `docs/PROGRESS.md`. 시작 전에 둘 다 읽는다.

## 빌드 (Windows PowerShell, 프로젝트 루트)
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
.\gradlew.bat connectedDebugAndroidTest   # 기기 연결 시
```
APK: `app\build\outputs\apk\debug\app-debug.apk`. adb: `$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe`.

## 규칙
- 사용자는 코드를 쓰지 않는다. 코드·설정·빌드·오류 수정·APK는 Claude가 직접 실행한다. 사용자에게는 휴대폰 연결·권한 허용·녹음·로그인 같은 조작만 요청한다.
- 기존 코드를 보존하고 작은 단위로 수정한다. 단계마다 PROGRESS.md에 '실제 실행한 명령과 결과'를 남기고 git 커밋한다.
- 버전은 `gradle/libs.versions.toml`에서만 바꾼다. 동적 버전·베타 금지. 바꾸면 README 버전 표 갱신.
- applicationId `com.idmlab.ansimgil` 유지.
- 실제·예시·모의 자료를 섞지 않는다(DataOrigin). 모의주행을 실제 운전으로 표시하지 않는다.
- 우회 경로에서 그 구간 접근 안내 금지(GuidanceEngine.targetsFor는 경로 위 구간만 대상).
- 공유는 ShareComposer의 허용 목록 결과만 내보낸다. 선택하지 않은 항목은 문자열·파일에도 없다.
- 권한은 기능을 쓸 때만 요청. 시작 시 일괄 요청 금지. 저장소·백그라운드 위치·BODY_SENSORS 요청 금지.
- 실제 과금·보험 가입·원격 가족 전송·외부 음성 복제·외부 분석 SDK 금지. 새 유료 서비스나 민감 정보 외부 전송이 필요하면 이유와 비용을 먼저 설명하고 결정받는다.
- 화면 문구에 개발 용어·'안전 보장'·'운전 가능 판정'·'인지능력 상승' 금지.
- Composable에 DB·파일·센서 처리를 직접 넣지 않는다. 빈 catch, `!!` 강제 처리 금지(시험 코드 제외).
- 실행하지 않은 빌드·시험을 통과했다고 쓰지 않는다.
