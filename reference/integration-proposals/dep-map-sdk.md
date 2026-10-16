# Android 담당 요청 — 지도 SDK 선택 및 의존성 추가 승인 (결정 후 갱신 예정)

**이전 설계 참고자료** — 새 개발팀의 확정 계약이나 새 코드의 실행 결과가 아닙니다.
최신 범위는 [개발 인계 기준](https://github.com/TUK-Mobile-Programming-1-2/dasi-siheung-docs/blob/main/docs/product-scope.md)을 우선합니다. 관리자 웹은 제외하며 이전 시제품 코드는 이관하지 않습니다.

작성일: 2026-10-02  
작성: Android 담당 (feat/app)  
수신: 기획·조정 담당  
상태: **지도 제공자 결정 대기 중 — 결정 후 이 파일을 갱신하고 기획·조정 담당에게 승인 요청**

---

## 미확정 상태

`docs/project/scope.md` §결정 대기에 따라 지도 제공자가 확정되지 않았다.  
현재 후보는 **KakaoMap SDK v2** 와 **Google Maps SDK** 두 가지다.  
Naver Map SDK는 현재 후보가 아니므로 임의로 추가하지 않는다.

---

## 결정 후 작성할 항목 (템플릿)

기획·조정 담당이 지도 제공자를 결정하면 아래 항목을 채워 승인을 요청한다.

### 채택 SDK

`[ KakaoMap SDK v2 | Google Maps SDK ]` — 결정 후 기재

### 의존성 (채택 시 기재, 버전은 공식 문서 확인 후 고정)

**KakaoMap SDK v2 선택 시:**

```kotlin
// build.gradle.kts (maven 저장소 추가 필요, 버전 재확인 필요)
implementation("com.kakao.maps.open:android:<version>")
```

저장소: Kakao Developers 포털 안내 참조 — 실제 URL 재확인 필요.

**Google Maps SDK 선택 시:**

```kotlin
// build.gradle.kts (버전 재확인 필요)
implementation("com.google.android.gms:play-services-maps:<version>")
```

Google Cloud Console에서 API 키 발급 필요.

### API 키 관리

- 지도 API 키는 `local.properties` 또는 환경 변수에 저장.
- `.env.example` / `local.properties.example`만 커밋.
- 코드 내 하드코딩 금지.

### 선택 이유 (결정 후 기재)

(기획·조정 담당 결정 시 이유를 여기에 기재)

### 비용·쿼터 확인 (결정 전 필수)

각 SDK의 실제 무료 쿼터 한도, 초과 과금 정책을 공식 요금 페이지에서 확인하고 기획·조정 담당에게 보고한다.  
단정 없이 실제 공식 페이지 기준으로 기재할 것.

---

## 기획·조정 담당 중계 요청

지도 제공자 결정 후 Android 담당에 통보를 요청한다.  
통보 후 Android 담당이 이 파일을 갱신하여 기획·조정 담당에게 승인 요청할 것이다.
