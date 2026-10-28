# User decisions on the gap-analysis questions (2026-10-26)

1. **Signup length:** Figma is the source of truth. The signup is C, D, E (steps 1/4–3/4) plus the F completion screen, for both creator and -Host.
2. **COM-01 field label style:** use the style Figma uses most. The tally over the local Figma extracts is 13sp Medium `color/text` ×8 versus 12sp Medium `text-sub` ×2. `DsTextField` already uses 13sp Medium text, so there is no code change.
3. **HST-03 layout:** to be designed in Figma later. Keep the current provisional layout.
4. **Reject semantics:** on hold. Recorded in the Google Docs frontend definition under the new "보류 항목" section at the end of "결정 기록과 알려진 갭" (inserted by Claude at the user's request). Until then the fake repository keeps removing rejected requests.
5. **COM-404:** owned by Lee Woojin. The ownership docs are Codex-owned, so Codex should update `frontend-ownership.md` and `teams.json`.
6. **Role-switch wording:** unify on "you can change it later" (나중에 바꿀 수 있다). Current code already says this (`AuthScreens.kt:109, 112`); the upcoming signup screens will use the same wording.
7. **HST-00 thumbnails:** done using the Figma assets.
   - Exported the Noto Emoji glyph nodes 703:13862 and 703:13882 read-only as SVG and converted them to `feature-provider/src/main/res/drawable/provider_ph_store.xml` and `provider_ph_picture.xml`.
   - `SpaceCard` draws them in white at 75% alpha (`color/on-media-sub`).
   - Built and installed; the emulator screenshot matches the Figma line art.
