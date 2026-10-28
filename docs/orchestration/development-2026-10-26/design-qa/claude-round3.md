# Design QA round 3 — Claude independent check

Written before reading `antigravity-round3.md`. Evidence: `compare/*-compare.png` (round 3), round 2 in `round2/`.
Capture note: in hardware-keyboard mode the emulator closes the screen on BACK even with the keyboard up, so the capture tool
now hides Gboard with its collapse button (tools/qa_capture.py). Production BACK behaviour with the keyboard open is not verified.

| Item | Result |
|---|---|
| HST-04 KV 12/16 Regular/Medium, 최종 합의 금액 CaptionBold (reverted per figma-provider-review-context 707:3583–3591) | PASS: card rows overlay Figma |
| HST-04 plan body 13/18 c.text (707:3601), section py-24 compensated for the 48dp `전체 보기` target | PASS: `활동 계획서`, body and `승인 전 확인` overlay Figma within about 2dp (diff 11.0→8.8%) |
| REG-04 FileRow 68dp (10dp vertical padding + 48dp 삭제) and 12dp gaps | PASS: rows overlay Figma within about 4dp |
| REG-02 edit icon x (end padding 8dp) | PASS by code; icons overlay Figma |
| COM-01-B `비밀번호를 잊으셨나요?` TopEnd | Over-corrected: the text is now about 12dp ABOVE Figma (app ≈519dp, Figma ≈531dp). Low. Suggest TopEnd plus top padding 12dp |
| R2-NOTE-01 `검수 방식` copy | Rejected: Figma 760:3977 copy is `주소·호실·면적·용도` (no spaces), identical to the app; the 2-line wrap in Figma is font metrics |
| Regressions on other screens | None seen (auth 11.9%, role 12.1%, provider 6.5%, REG-01 13.7%, REG-02 10.9%, REG-03 10.8%, REG-05 11.1%) |

Lesson recorded: the round-1 RV-02/RV-04 recommendations (14/22 body, 13sp KV) came from eyeballing pixels and were wrong.
From now on, check typography against `figma-*-context.txt` before changing it.
