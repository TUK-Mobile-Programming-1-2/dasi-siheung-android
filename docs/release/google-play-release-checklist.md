# 다시, 시흥 (dasi-siheung-android) — Google Play 출시 체크리스트 및 프론트엔드 정리

기준: 2026-11-20 · 대상 앱: `다시, 시흥` (`dasi-siheung-android`)

이 문서는 Google Play 출시 요건 중 Android 프론트엔드(`common` 담당 범위)에서 완료한 설정·구현과, Play Console / 웹 / 운영 측에서 확정해야 하는 남은 선결 조건을 구분해 기록한다.

---

## 1. Android 빌드 · 서명 · R8 · 16 KB 정렬

| 항목 | 현재 상태 | 상세 |
| --- | --- | --- |
| `targetSdk` / `compileSdk` / `minSdk` | 코드 반영 완료 | `targetSdk = 36`, `compileSdk = 37`, `minSdk = 26` (`app/build.gradle.kts`) |
| 16 KB 페이지 크기(.so ELF `PT_LOAD` 정렬) | 확인 완료 | `app-release.aab` 내 64-bit 네이티브 라이브러리(`arm64-v8a`, `x86_64`) 모두 `p_align = 0x4000` (16 KB) |
| R8 코드 축소 · 리소스 축소 | 코드 반영 완료 | `release` 빌드에서 `isMinifyEnabled = true`, `isShrinkResources = true`, `app/proguard-rules.pro` 적용 |
| AAB 빌드 및 CI 검증 | 코드 반영 완료 | `:app:bundleRelease` 생성 및 `.github/workflows/android-ci.yml`에 포함 |
| 업로드 서명 설정 분리 | 로컬 키스토어 생성 완료 | `keystore.properties`(템플릿 `docs/release/keystore.properties.example`) 및 `dasi-upload-keystore.jks`(Git 제외, `alias=dasi-upload`, RSA 2048-bit, 10,000일) 생성 및 서명 AAB/APK 빌드 검증 완료 |
| 카카오 릴리즈 키 해시 / 인증서 지문 | 추출 완료 (콘솔 등록 대기) | **Kakao Release Key Hash**: `0075TWXM+fVki1fIbcuWMRajOVo=`<br>**Upload Key SHA-1**: `D3:4E:F9:4D:65:CC:F9:F5:64:8B:57:C8:6D:CB:96:31:16:A3:39:5A`<br>**Upload Key SHA-256**: `D1:A1:E7:B0:A6:8E:E6:44:2D:2F:BD:70:03:68:A4:F5:51:7C:25:C0:34:73:AB:72:46:92:8C:09:2D:39:FF:92` |
| 정적 약관 · 개인정보 · 계정삭제 HTML 4종 | 작성 완료 | `docs/release/legal-pages/privacy.html`, `terms.html`, `location-terms.html`, `account-deletion.html` (Vercel / GitHub Pages 즉시 호스팅 가능) |
| 앱 ID · 버전 코드/이름 주입 | 코드 반영 완료 | `-PdasiApplicationId=...`, `-PdasiVersionCode=...`, `-PdasiVersionName=...` 지원(기본: `com.dasisiheung.android`, `1`, `0.1.0-dev`) |
| 적응형 런처 아이콘 + `<monochrome>` | 코드 반영 완료 | `mipmap-anydpi/ic_launcher.xml`, `ic_launcher_round.xml` 모두 `@mipmap/ic_launcher_foreground` + `<monochrome>` 적용, 구 `mipmap-anydpi-v26` 및 템플릿 drawable 정리 |

### 배포용 서명 AAB 빌드 명령 예시

`keystore.properties`를 Git 제외 경로에 두고 아래처럼 실행한다(실제 배포 전 웹 URL·버전·키스토어 확정 필수):

```sh
./gradlew :app:bundleRelease \
  -PdasiApplicationId=<최종-applicationId> \
  -PdasiVersionCode=<정수-버전코드> \
  -PdasiVersionName=<버전명> \
  -PdasiPrivacyPolicyUrl=https://<도메인>/privacy \
  -PdasiTermsUrl=https://<도메인>/terms \
  -PdasiLocationTermsUrl=https://<도메인>/location-terms \
  -PdasiAccountDeletionUrl=https://<도메인>/account/delete \
  -PdasiSupportEmail=<지원-이메일>
```

---

## 2. 권한 · 광고 ID · 개인정보 · Data Safety

### 선언된 권한 (병합된 `release` Manifest 기준)

| 권한 | 용도 | 비고 |
| --- | --- | --- |
| `android.permission.INTERNET` | 백엔드 HTTPS API·카카오 지도·FCM 통신 | 런타임 팝업 대상 아님 |
| `android.permission.ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION` | 탐색 지도에서 내 주변 공간 찾기(선택) | 거부해도 지역 칩·지도 이동으로 이용 가능(`PermissionGuideScreen`) |
| `android.permission.POST_NOTIFICATIONS` | Android 13+ 채팅·신청·문의 답변 푸시 알림(선택) | 스플래시/로그인 화면을 가리지 않고 **로그인 후 첫 화면 진입 시점**에 1회 요청 |
| 사진·문서 접근 권한 (`READ_MEDIA_*`, `EXTERNAL_STORAGE`) | **선언 안 함** | Android Photo Picker(`PickVisualMedia` / `PickMultipleVisualMedia`) 및 시스템 문서 선택기(`OpenDocument`)만 사용 |
| 광고 ID (`AD_ID`, `ACCESS_ADSERVICES_*`) | **제거됨 (`tools:node="remove"`)** | 앱 내 광고 없음. `google_analytics_adid_collection_enabled=false`, `google_analytics_default_allow_ad_personalization_signals=false` 함께 선언 |

### Data Safety 및 SDK 기재 참고

- **로컬 보안**: `android:allowBackup="false"`, `data_extraction_rules.xml` 및 `backup_rules.xml`에서 모든 도메인 백업·기기 전송 제외, 토큰 저장은 Android Keystore 기반 AES-GCM(`EncryptedFileSessionStore`), 릴리스 API는 HTTPS 강제(`core-data/build.gradle.kts`).
- **수집·전송 데이터 항목(실제 API 및 SDK 기준)**:
  - 계정 정보: 이메일, 이름, 휴대폰 번호, 역할(`USER`/`PROVIDER`), 비밀번호(인증 시 서버 전송)
  - 프로필/콘텐츠: 프로필 사진, 커뮤니티 게시글/댓글/사진, 이용 신청/협상 내역, 채팅 메시지, 후기, 전후 활동 사진, 1:1 문의, 신고 내역
  - 위치: 선택적 기기 위치(지도 주변 검색 시)
  - 기기 토큰/진단: FCM 푸시 토큰(`PUT/DELETE /api/v1/members/me/push-tokens`), Firebase Analytics 이벤트(광고 ID 비활성화)
- **제3자 SDK**: Firebase Cloud Messaging, Firebase Analytics(광고 ID 비활성화 상태), Kakao Map SDK.

---

## 3. 계정 삭제 · 약관 · 문의 링크

- **앱 내 계정 삭제**: `설정 → 계정 정보 → 회원 탈퇴` (`POST /api/v1/members/me/withdraw`)
  - 비밀번호 확인 후 탈퇴 처리, 진행 중인 신청이나 확정된 예약이 있으면 서버 `409 WITHDRAWAL_BLOCKED_BY_APPLICATION`에 맞춰 안내 다이얼로그 표시.
  - 탈퇴·로그아웃·계정 전환 시 메모리 상태, 채팅 알림, 로컬 세션, FCM 토큰 무효화, 앱 디스크 캐시(`cacheDir`) 정리.
- **앱 밖 웹 계정 삭제 요청 경로 & 공개 약관 링크**:
  - `LegalConfig`(`core-data`)가 `-PdasiPrivacyPolicyUrl`, `-PdasiTermsUrl`, `-PdasiLocationTermsUrl`, `-PdasiAccountDeletionUrl`, `-PdasiSupportEmail`을 HTTPS/이메일 검증 후 `BuildConfig`로 주입.
  - 로그인/회원가입 하단 링크(`개인정보 처리방침 · 서비스 이용약관`), 회원가입 약관 `보기`, `설정 → 앱 정보`, `계정 정보 → 앱 밖에서 계정 삭제 안내`에서 해당 화면·링크로 연결.
  - URL 미주입 시에는 임의 문구나 가짜 약관 본문을 노출하지 않고 `DOCUMENT_UNAVAILABLE_NOTICE` 안내를 유지함(Codex F1 정책).

---

## 4. Play Console 입력 및 출시 전 비프론트엔드 선결 항목

프론트엔드 코드/빌드 설정 외에 팀·운영·Play Console에서 반드시 완료해야 하는 항목:

1. **공개 웹 문서 URL 호스팅 및 빌드 주입**: 개인정보처리방침, 서비스 이용약관, 위치기반서비스 이용약관, 앱 밖 웹 계정 삭제 요청 URL, 문의 이메일 확정 후 `-Pdasi...` 플래그로 주입(Play Console 스토어 등록정보에도 동일 개인정보처리방침 URL·삭제 URL 입력).
2. **실제 배포용 서명 키 & Firebase 설정**:
   - Play Console **Play App Signing** 활성화 및 업로드 키스토어(`keystore.properties`) 생성·안전 보관.
   - 운영 Firebase 프로젝트의 `app/google-services.json` 및 운영 `KAKAO_NATIVE_APP_KEY`(`.env`) 적용 후 최종 서명 AAB 생성.
   - `dasiApplicationId`, `dasiVersionCode`, `dasiVersionName` 최종 확정.
3. **Play Console 선언 항목**:
   - **건강 앱 선언**: 건강·의료 기능 없음으로 선언.
   - **광고 선언**: 앱 내 광고 없음 / 광고 ID 미사용(`AD_ID` 제거 반영).
   - **타겟 연령 및 콘텐츠 등급(IARC)**: 만 14세 이상 대상(회원가입 필수 약관 `Age14`), 사용자 생성 콘텐츠(커뮤니티·채팅·후기) 포함 및 신고/차단 기능 제공 사실 반영.
   - **앱 액세스(심사용 로그인)**: Google 심사자가 로그인 제한 기능(창작자/공간 제공자)을 상시 검증할 수 있도록 OTP 장애 없는 재사용 가능 심사용 계정 2종(창작자·제공자)과 영문/한글 로그인 안내 제공.
4. **스토어 등록 자료(§5.2)**:
   - 앱 이름(30자 이내, 예: `다시, 시흥`), 간단한 설명(80자 이내), 자세한 설명(4,000자 이내).
   - 512×512 PNG 앱 아이콘(alpha), 1024×500 Feature Graphic(투명도 없는 PNG/JPG), 실제 앱 스크린샷 최소 2장(홈 → 탐색 지도 → 공간 상세 → 이용 신청/협상 → 1:1 채팅 → 공간 제공자 관리 순 권장).
5. **신규 개인 개발자 계정 비공개 테스트(해당 시)**: 실기기 인증 완료, 최소 12명 테스터 14일 연속 opt-in 유지 후 프로덕션 액세스 신청.
