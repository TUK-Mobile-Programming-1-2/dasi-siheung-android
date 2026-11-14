# #86 셀프 보안 리뷰 — Codex, 2026-11-14

리뷰 진행 기록: 사용자 요청에 따라 #86 본인 변경만 점검한다. 다른 세션 코드는 읽기 전용이다. 수정 소유권은 이 세션이 추가한 RemoteProviderRepository.kt의 사진 URL 매핑/검증 함수와 ProviderMySpaceRepositoryTest.kt에만 한정한다. 공개 사진 URL이 Coil에 로컬 경로로 넘어가지 않게 검증하고 해당 모듈 테스트를 한 번 실행한다. ProviderViewModel.openSpaceDetail(id: String) 시그니처와 ProviderHost.kt는 유지한다. 최종 결과는 이 파일에 이어 기록한다.

## 최종 결과

Critical/High/Medium 보안 결함은 이번 #86 코드 검토에서 확인하지 못했다. Low 1건은 아래와 같이 직접 보완했다. 이는 **작성자의 셀프 리뷰**이며 독립 Argon 보안 수락을 대체하지 않는다.

### Low — PLAUSIBLE 악용 경로: 기본 URL이 없는 사진 경로가 로컬 파일 입력으로 해석될 수 있음 (보완 완료)

- 최초 위치: `feature-provider/src/main/kotlin/com/dasisiheung/android/feature/provider/RemoteProviderRepository.kt:237` 및 `:274`의 ImageUrls.resolve 직접 호출(수정 전 줄 번호).
- 근거: `core-data/src/main/java/com/dasisiheung/android/core/data/remote/ApiClient.kt:78`의 resolve는 baseUrl이 빈 상태에서 `/data/user/0/fixture/files/private.jpg`를 그대로 절대 경로 형태로 반환한다. 기존 DsImage는 그 문자열을 Coil AsyncImage에 전달한다. 로컬 캐시의 **실제 Coil 3.3.0 소스** `StringMapper.kt`, `FileUriFetcher.kt`, `util/utils.kt::isFileUri`에서 문자열을 Uri로 변환하고 scheme이 없는 경로도 파일 fetcher 대상으로 삼는 것을 확인했다. [Coil의 공식 이미지 파이프라인 설명](https://coil-kt.github.io/coil/image_pipeline/)도 URI/File을 처리하는 fetcher 구성을 설명한다.
- 실패 시나리오/확신 경계: provider repository가 ImageUrls.baseUrl 초기화 전에 사용되고 서버 사진 필드가 앱에서 읽을 수 있는 로컬 이미지의 절대 경로를 반환하면 사진 로더가 네트워크 대신 파일을 시도할 수 있다. 경로 전달·로더 해석은 소스로 확인했다. 공격자가 정상 backend의 사진 URL을 임의 지정할 수 있다는 사실이나 운영 유출은 확인하지 않았으므로 **악용 가능성은 PLAUSIBLE**이다. 임의 파일의 외부 전송/토큰 탈취까지 주장하지 않는다.
- 직접 수정: `RemoteProviderRepository.kt:230`의 본인 소유 `providerPhotoUrl` 검증 함수를 추가하고 목록 썸네일·사진 상세/업로드/정렬 매핑에 적용했다. 원본의 비네트워크 scheme, 잘못된 URI, 해석 후 host/scheme이 없는 경로, URL user-info를 거절한다. 유효한 HTTP(S)와 기본 URL로 해석되는 상대 경로는 유지한다. 결과가 null이면 기존 이미지 없음 UI를 쓴다. 공유 ImageUrls/DsImage/의존성은 수정하지 않았다.
- HTTP는 기존 debug emulator 호환 때문에 허용하며, 실제 cleartext 허용 여부는 앱 네트워크 정책이 판단한다. HTTPS host allowlist나 redirect 정책 변경을 완료했다고 주장하지 않는다. #86 사진은 기존 계약상 공개 리소스이며 비공개 증빙 URL은 계속 매핑하지 않는다.
- 검사: 본인 `ProviderMySpaceRepositoryTest.photoMappingRejectsLocalPathsWithoutABaseAndNonNetworkSchemesOrCredentials` 추가. 기본 URL 없음/있음, file/content, user:secret@host, 잘못된 HTTPS, 정상 HTTPS·상대 경로·debug HTTP를 확인한다.

## 사용자 지정 보안 항목별 결과

| 항목 | 검토 근거 / 결과 |
| --- | --- |
| 로그·toString 개인정보 | `ProviderData.kt:39,353,369`, `ProviderViewModel.kt:114`: Space/ServerPhoto/SpaceDetail/ProviderUiState는 이름·주소·사진 URL·검수 사유·신청 상세를 출력하지 않는다. 추가된 #86 경로에서 로그 호출은 찾지 못했다. 검수 사유는 UI의 일반 텍스트로만 표시한다. |
| 인증·권한 / 남의 신청·공간 | RemoteProviderRepository의 모든 보호 조회는 origin을 가진 AuthorizedCalls.read를 이용한다(`RemoteProviderRepository.kt:184`, `ServerSession.kt:166`). 401/403 조회 메시지는 고정 문구다. 신청 상세는 요청 ID와 spaceId를 대조하고, 공간 상세는 요청 ID와 draft.spaceId를 대조한다(`ProviderViewModel.kt:972,1001`). 임의 ID를 보내도 클라이언트가 소유권을 보장하는 것은 아니며 서버의 공간 소유자/신청 당사자 검증이 필수다. 서버 IDOR 부재는 실서버에서 검증하지 않았다. |
| 입력 검증 | Space ID는 기존 repository의 Long 변환/Retrofit 경로 인자를 거친다. 변환 오류/대상 불일치에는 일반 조회 실패 문구를 표시한다. #86은 등록·업로드의 기존 개수·크기·MIME·content URI·중복 전송 방지 검증을 완화하지 않았다. |
| URL·이미지 로딩 | 위 Low 보완 완료. 기존 Coil 경로에서 인증 헤더를 붙이는 #86 코드나 커스텀 이미지 클라이언트를 추가하지 않았다. 개인 증빙 signed URL은 `toServerProof`에서 계속 버리며 사진 미리보기에 전달하지 않는다. 디스크/메모리 이미지 캐시는 공개 사진에 한정한다는 계약 전제다. 실제 TLS/redirect/거대한 이미지 자원 소모는 기기에서 검증하지 않았다. |
| 에러 메시지 정보 누출 | 신규 공간/신청 조회의 일반 예외·응답 ID 불일치에 stack trace, URL, 내부 예외 원문을 UI/로그로 출력하지 않는다. Remote read 401/403도 고정 문구다. 사용자 텍스트는 Text로 렌더링하며 HTML/WebView/명령 실행을 도입하지 않았다. |
| 계정 전환·이전 데이터 | sessionEnded에서 active=false, 상세 ticket 증가, scope 취소, 전체 UiState 교체와 SavedStateHandle 제거를 한다. denied도 신규 상세 map/spaceInfo를 비운다(`ProviderViewModel.kt:224,236`). 신규 모델은 SavedStateHandle 저장 목록에 넣지 않았다. 새 테스트에서 신청 상세·공간 상세를 채운 뒤 계정 종료와 늦은 공간 응답을 발생시켜 두 모델·목록·저장 상태가 비어 있고 재진입도 거절됨을 확인했다. 필터 변경/뒤로 가기의 늦은 응답 회귀 검사도 유지한다. |

## 변경·검증 결과

직접 고친 파일은 본인 소유 범위 3개다.
1. RemoteProviderRepository.kt: 사진 URL 검증 함수와 본인 사진 매핑 호출.
2. ProviderMySpaceRepositoryTest.kt: URL 거절/정상 매핑 보안 회귀 검사.
3. ProviderMySpaceStateTest.kt: 세션 종료 후 상세 데이터 제거·늦은 응답 차단 검사.

`ProviderViewModel.openSpaceDetail(id: String)` 이름·시그니처와 ProviderHost.kt는 수정하지 않았다. 다른 세션 #87/#91/채팅 코드는 수정하지 않았다.

리뷰 검증으로 `./gradlew :feature-provider:testDebugUnitTest` **1회 실행**, **263/263 통과**. 본인 테스트는 MySpaceRepository 4/4, MySpaceState 6/6 통과. 로그는 `provider-issue87-issue86-verification-2026-11-14.log`. `git diff --check` 통과. APK 재빌드·기기 조작·실계정/운영 파일 시험·integration CI·remote write는 미실행이다.

후속 사용자 요청(Claude의 #86 성능 리뷰)은 이 두 리뷰를 마친 다음 별도로 처리한다. 해당 상세 캐시 보완의 수정/검증은 #86 작업 기록에 남기며 이 보안 테스트 시점과 구분한다.

후속 기록: 두 리뷰 완료 후 별도 사용자 요청으로 본인 `loadMySpaceRequestDetails`의 ID별 캐시를 보완했다. 영속 저장을 추가하지 않았고 세션/접근 거절 시 캐시 제거는 유지했다. 해당 변경 후 ProviderMySpaceStateTest **8/8**(계정 종료·늦은 응답 검사 포함)을 별도로 확인했다. 자세한 내용은 `../development-2026-11-14/issue-86-codex.md`의 Cache follow-up completed를 참고한다. 리뷰 단계 전체 263개 통과와 후속 캐시 단계 8개 통과를 구분한다.
