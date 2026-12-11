# FocusShift — 출·퇴근 시간대별 앱·알림 제어 (Android)

명세서 「출·퇴근 시간대별 앱·알림 제어 앱 개발명세서」 1~3단계 구현.
Kotlin · Jetpack Compose · Hilt · DataStore · Room · WorkManager, Clean Architecture + MVVM. `minSdk 26` / `compileSdk 37` / `targetSdk 36`.

## 빌드
```bash
./gradlew testDebugUnitTest assembleDebug   # app/build/outputs/apk/debug/app-debug.apk
```
`local.properties` 의 `sdk.dir` 은 `/home/app_builder/projects/sdk37` — SwiftHive 운영 SDK(`public_html/android-sdk`)를 심볼릭 링크로 공유하고
`platforms/android-37.0` 만 따로 설치한 SDK 루트다. 운영 SDK 에 플랫폼을 추가하면 SwiftHive 재빌드 화면의 targetSdk 선택지(`installed_platforms()`)가 바뀌기 때문에 분리했다.

## 릴리스 서명
```bash
./gradlew assembleRelease bundleRelease   # apk/release/app-release.apk, bundle/release/app-release.aab
```
키는 프로젝트 밖 `/home/app_builder/projects/keys/focusshift/` 에 있다(`focusshift-release.jks` + `keystore.properties`).
다른 위치면 `-Pfocusshift.keystoreProperties=/경로/keystore.properties`. 파일이 없으면 서명 없는 릴리스가 나온다.
인증서 SHA-256: `56:22:5C:E9:48:92:87:0A:41:6C:BC:C3:7E:EC:17:26:7D:1B:DF:CB:94:D6:60:53:4D:A7:7B:06:E7:01:9B:28`.
**키를 잃으면 같은 패키지로 업데이트를 낼 수 없으니 반드시 따로 백업한다.**

## 구조
| 계층 | 파일 | 역할 |
|---|---|---|
| domain | `ModeEvaluator` | 글로벌 스위치 → 오버라이드(만료 포함) → 요일·시각으로 WORK/PERSONAL 판정, 다음 전환 시각 계산. 야간 근무(22:00~06:00) 지원 |
| domain | `NotificationPolicy` | 알림 1건 → Ignore / Allow / Snooze(ms) / Cancel. 순수 함수 |
| domain | `ObserveModeUseCase` | 설정 변경·전환 시각에 맞춰 모드를 Flow 로 방출(최대 60초마다 재평가) |
| data | `SettingsDataStore`, `FocusDatabase` | DataStore(일정·스위치), Room(`monitored_apps`, `notification_action_logs`) |
| system | `FocusNotificationListenerService` | 알림 스누즈/숨김 + 일상 모드 진입 시 이미 떠 있는 알림 정리 + 실행 감지 루프 호스팅 |
| system | `LaunchMonitor` | 방식 B. `UsageStatsManager` 이벤트 0.8초 폴링(화면 켜짐·일상 모드일 때만) → `BlockOverlayActivity` |
| system | `ModeSync` | 정합성 보정 단일 진입점: 모드 계산 → 전환 안내 알림 → 다음 전환 알람 예약 → 리스너 재바인딩 |
| system | `ModeAlarmReceiver`, `SystemEventReceiver`, `ModeSyncWorker` | 정시 알람 / 부팅·시간·시간대 변경 / 15분 주기 안전망 + 30일 지난 로그 정리 |
| ui | 상태·일정·대상 앱·기록 4화면, `BlockOverlayActivity`, `LauncherActivity` | |

## 설계 결정
- **실행 감지는 포그라운드 서비스 없이 알림 리스너 안에서 돈다.** 시스템이 바인딩한 NotificationListenerService 는 백그라운드 액티비티 실행 제한의 예외라서 차단 화면을 띄울 수 있다. 따라서 방식 B 도 알림 접근 권한이 있어야 동작한다.
- **커스텀 런처(방식 A)는 기본 비활성 컴포넌트.** 앱에서 켜야 홈 앱 선택지에 나타나고, 지정은 표준 `ACTION_HOME_SETTINGS` 화면에서 사용자가 한다.
- **`QUERY_ALL_PACKAGES` 미사용.** `<queries>` 의 MAIN/LAUNCHER 인텐트로 런처 아이콘이 있는 앱만 조회.
- **`USE_EXACT_ALARM` 미사용**(알람·캘린더 앱 전용 정책). `SCHEDULE_EXACT_ALARM` 이 없으면 부정확 알람으로 대체하며, 리스너가 60초마다 재평가하므로 제어 자체는 유지된다(전환 안내만 늦을 수 있음).
- 스누즈 정책값(`snoozeDurationMillis`): `-1` = 출근 시각까지, `0` = 숨김(cancel), 그 외 = 해당 ms.
- 수동 오버라이드는 기본적으로 **다음 일정 전환 시각에 자동 해제**된다("1시간 근무 모드"도 제공).
- Clock 은 호출 때마다 시스템 시간대를 다시 읽는다(출장 중 시간대 변경 대응).

## 명세서와 다른 점
- `hilt 2.61.1` → **2.61** (2.61.1 은 Maven Central 에 없음).
- KSP `2.2.21-2.0.5` 가 AGP 9 내장 Kotlin 과 호환되지 않아 `android.builtInKotlin=false` + `org.jetbrains.kotlin.android` 플러그인 사용.
- 명세서에 없는 보조 라이브러리: `core-ktx`, `lifecycle-runtime-compose`(`LifecycleResumeEffect`).
- 방해금지 모드(`ACCESS_NOTIFICATION_POLICY`, 선택 항목)는 구현하지 않았다.

## 한계 / 미검증
- **실기기·에뮬레이터 검증 안 됨.** 이 서버에는 에뮬레이터가 없어 빌드·단위 테스트(16건)·lint(오류 0)까지만 확인했다.
- 이미 스누즈된 알림은 오버라이드로 근무 모드로 바꿔도 즉시 돌아오지 않는다(리스너용 unsnooze API 없음). 화면에 안내 문구 있음.
- 스토어 외 설치 시 Android 13+ 에서 알림 접근이 '제한된 설정'으로 막힐 수 있다 → 앱 정보에서 '제한된 설정 허용' 안내.
- 일시 허용(5분)은 프로세스 메모리에만 있다.
