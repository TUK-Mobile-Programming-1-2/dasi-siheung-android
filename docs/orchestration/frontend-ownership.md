# 프론트엔드 담당 배정

소유자: test GPT/Codex 팀장. 사용자 지시 2026-10-22.

- common: 이우진. 인증·공통 컴포넌트 및 02 공통(마이·설정·채팅 목록·신고·권한 안내·공통 시스템).
- provider: 이우진. 제공자 전용 페이지(HST·REG 등).
- user: 김예지. 창작자 전용 홈·동네생활·대화방·내 활동 등.
- 공통 채팅 목록과 공통 기능은 common, 제공자 채팅은 provider, 창작자 대화방은 user로 경계를 구분한다.
- Google Docs 프론트엔드 개발 정의서의 담당표와 02 공통 화면 담당 문구를 수정하고 재확인했다.
- 이번 배정 변경은 앱 구현 착수 지시가 아니다. 코드 수정은 파일 소유권을 배정한 후 수행한다.
- 다른 저장소·Figma·Notion 읽기 전용 경계는 유지한다. 이번 Google Docs 담당 문구 변경만 사용자가 명시적으로 허용했다.

원본: https://docs.google.com/document/d/1dydZibHiavHCt_45MGihlIlie24r-1rmVcQ49KpNBJo/edit?tab=t.0

## Superseding assignment — 2026-10-26

The current Google Docs modified on 2026-10-25 moves 02 common screens and the shared bottom navigation to Kim Yeji. Lee Woojin now owns 01 auth/onboarding, 06 provider and 08 admin web. Earlier common-screen assignments above are historical. Android common worktree is retained for auth/build foundations only. Read development-2026-10-26/work-plan.md; source originals remain read-only.

## Confirmed gap-analysis decisions — 2026-10-26

COM-404 is assigned to Lee Woojin, per the user decisions recorded in `development-2026-10-26/gap-analysis/decisions.md`. This is a narrow addition; 02 common screens and the shared bottom bar, and 03–05 including USR-02, remain Kim Yeji ownership. Signup follows the four-part Figma journey (C/D/E plus F completion). HST-03 design and reject semantics remain deferred. No automatic implementation, integration or push follows from this ownership record.
