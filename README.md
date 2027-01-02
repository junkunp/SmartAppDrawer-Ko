# 스마트 앱 서랍 (Smart App Drawer · 한국어판)

> [feiflyfly/SmartAppDrawer](https://github.com/feiflyfly/SmartAppDrawer) (MIT License, Copyright (c) 2026 feiflyfly)의 **한국어 포크**입니다.
> 원본의 모든 기능을 유지하면서 **UI 전체를 한국어로 번역**하고, **한국에서 많이 쓰는 앱 자동 분류 규칙**(카카오톡·네이버·쿠팡·배달의민족·토스·카카오뱅크·KB·신한·우리·하나·당근·CGV·메가박스·롯데시네마·티맵·카카오맵·네이버지도·유튜브·넷플릭스·웨이브·티빙·쿠팡플레이·멜론·스포티파이·밀리의서재·노션·슬랙·듀오링고·삼성월렛·PASS·정부24·실손24·홈택스·코레일톡·SRT·야놀자·여기어때 등)과 **한글 초성 검색(ㅋㅋㅇㅌ → 카카오톡)** 을 더했습니다.

- 원본(중국어): [README.zh-CN.md](README.zh-CN.md) · [English](README.en.md)
- 원본 저장소: <https://github.com/feiflyfly/SmartAppDrawer>
- 라이선스: [MIT](LICENSE) (원 저작권 고지 유지)

---

## ⬇️ 다운로드 및 설치

1. 이 저장소의 **[Releases](../../releases/latest)** 페이지에서 `SmartAppDrawer-KO-v*.apk` 파일을 받습니다.
2. 휴대폰에서 APK를 열고, "출처를 알 수 없는 앱 설치"를 허용해 설치합니다.
3. Play 프로텍트가 "알 수 없는 앱" 경고를 띄울 수 있습니다. 이 앱은 Play 스토어에 등록되지 않은 오픈소스 빌드이므로, 경고창에서 **"무시하고 설치"** 를 선택하세요.

> **업데이트 참고**: `v2.6.8-ko.5`부터는 고정 서명 키로 서명하므로 이후 새 버전은 기존 앱을 지우지 않고 **덮어쓰기 설치**할 수 있습니다. `v2.6.8-ko.4` 이하(임시 서명 키)에서 올라올 때만 기존 앱을 **한 번 삭제 후 설치**하세요. 저장소 관리자가 GitHub Secrets(`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`)에 같은 서명 키를 등록하면 CI 빌드도 계속 같은 키로 서명합니다.
> 원본 앱(SmartAppDrawer)이 이미 설치돼 있다면 서명 키가 달라 함께 설치되지 않으니, 원본은 삭제하고 설치하세요.

## 주요 기능

| 기능 | 설명 |
| :--- | :--- |
| **오프라인 규칙 엔진** | 27개 분류 · 416개 예외 · 1,411개 키워드/정규식이 앱에 내장되어 있어 인터넷 없이도 즉시 분류됩니다. |
| **분류 목록(27개)** | 소셜·메신저, 배달, 외식·카페, 장보기·마트, 쇼핑·결제, 금융·은행, 지도·교통, 택배·배송, 공공·행정, 통신·공과금, 운동·건강, 취업·구인, 부동산·주거, IT·커뮤니티, 영상·음악, 브라우저, VPN·프록시, 비밀번호·보안, 클라우드·저장소, 사진·편집, 업무·학습, AI·생산성, 게임, 생활서비스, 도구, 시스템, Google 앱 |
| **한 앱에 여러 태그** | 예: 카카오페이 → `쇼핑·결제` + `금융·은행`, 삼성월렛 → `금융·은행` + `쇼핑·결제`. |
| **검색** | 앱 이름 부분 문자열, 한글 초성(`ㅋㅋㅇㅌ`), 패키지명, 분류명으로 검색하고 Enter로 첫 결과를 바로 실행합니다. |
| **선택형 AI 분류** | Gemini(기본 모델 `gemini-3.5-flash-lite`) · DeepSeek · Qwen DashScope · SiliconFlow · ModelScope · 로컬 Ollama · 사용자 지정 OpenAI 호환 주소를 지원합니다. API Key는 Android Keystore(AES-256-GCM)로 암호화 저장됩니다. |
| **디자인** | 심리스 그리드 / 배경 비침 / 순수 배경 / 미니멀 프리셋, 로컬 배경 흐림, 서드파티 아이콘팩, 라이트·다크 모드. |
| **편의 기능** | 빠른 설정 타일, 홈 화면 분류 위젯, 분류 이름 변경·병합·정렬·아이콘 변경, 백업/복원(JSON). |

## 권한과 개인정보

| 권한 | 사용 목적 |
| :--- | :--- |
| `QUERY_ALL_PACKAGES` | 실행 가능한 앱 목록을 읽어 분류하기 위한 핵심 권한 |
| `INTERNET`, `ACCESS_NETWORK_STATE` | (선택) 사용자가 직접 실행한 규칙 동기화, 업데이트 확인, 사용자가 설정한 AI API 호출, VPN 상태 표시 |
| `REQUEST_DELETE_PACKAGES` | (선택) 길게 누르기 메뉴의 앱 삭제 바로가기 |
| `PACKAGE_USAGE_STATS` | (선택, 사용자가 설정에서 허용) 「자주 쓰는 앱 / 최근」 정렬 정확도 향상 |

- **숨겨진 서버·트래픽·트래킹 코드는 없습니다.** 앱이 접속하는 곳은 ① 사용자가 직접 누를 때만 규칙 사전을 받아오는 jsDelivr / GitHub Raw(이 저장소), ② 사용자가 직접 누를 때만 확인하는 GitHub Releases API, ③ 사용자가 직접 설정한 AI API 주소뿐입니다.
- READ_SMS, 연락처, 통화 기록, 접근성 서비스, 알 수 없는 앱 설치 권한은 **요청하지 않습니다**.
- 앱 목록은 기기 밖으로 전송되지 않으며, AI 분류를 직접 실행할 때만 분류 대상 앱의 이름·패키지명이 사용자가 지정한 API로 전송됩니다.

## 소스에서 빌드하기

JDK 11 이상(CI는 17 사용)과 Android SDK(`build-tools;35.0.0`, `platforms;android-35`)가 필요합니다. Gradle 없이 `aapt2`/`javac`/`d8`/`apksigner`를 직접 호출하는 `build.sh`를 사용합니다.

```bash
export ANDROID_SDK_ROOT=/path/to/android-sdk
export APP_KS_PASS="your-keystore-password"
export APP_KS_ALIAS="smartappdrawer"   # 선택, 기본값 smartappdrawer
./build.sh
```

- 산출물: `dist/SmartAppDrawer-KO-v2.6.8-ko.5.apk`
- `keystore/appdrawer-release.jks`가 없으면 로컬 서명 키를 자동 생성합니다. **`.jks`와 비밀번호는 절대 커밋하지 마세요.**
- GitHub Actions(`.github/workflows/build-apk.yml`)가 `probe`/`main` 브랜치에 푸시할 때마다 APK를 빌드해 Artifact와 Releases에 올립니다.
- 규칙 검증: `python3 scripts/validate_rules.py assets/default_rules.json` (0 errors)
- 핵심 로직 테스트: `tests/CoreLogicTest.java` (org.json 필요, 134개 검증)

## 원본과의 차이 (한국어 포크 변경 내역)

- 앱 이름: `스마트 앱 서랍`, UI 문자열 전면 한국어화(버튼·설정·온보딩·토스트·오류 메시지·AI 프롬프트)
- 분류 27개 및 규칙 사전(`assets/default_rules.json`) 한국어화 + 한국 앱 예외/키워드 추가(중국어 규칙 제거, `기타` 분류 없음)
- 한글 초성 검색 지원(`PinyinHelper`에 초성 추출 추가, 기존 중국어 병음 검색 유지)
- 여러 앱 선택(일괄 분류): 길게 누르기 메뉴의 「여러 앱 선택」 또는 상단 「선택」 버튼으로 들어가 여러 앱을 체크한 뒤 「분류 이동」으로 한 번에 분류를 바꿉니다(전체 선택/해제, Back으로 취소).
- 규칙 동기화·업데이트 확인 주소를 이 포크 저장소(`junkunp/SmartAppDrawer-KO`)로 변경
- 앱 정렬에 한국어 로케일 적용, 기본 분류명 판별(`CategoryIcons`) 한국어 대응
- Gemini 기본 모델을 `gemini-3.5-flash-lite`로 갱신(`reasoning_effort=minimal` 자동 적용)
- 화면 가장자리 핸들(엣지 핸들)과 관련 권한(`SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`)을 완전히 제거하고, 빠른 설정 타일·홈 화면 분류 위젯을 기본 입구로 사용
- 고정 서명 키(`smartappdrawer-ko-release.jks`, alias `smartappdrawer`)로 서명해 이후 업데이트를 덮어쓰기 설치
- `versionName`은 `2.6.8-ko.5` (원본 v2.6.8 기반)

## License

[MIT License](LICENSE) — Copyright (c) 2026 feiflyfly (원본 SmartAppDrawer). 한국어 포크 또한 동일한 MIT 라이선스로 배포합니다.
