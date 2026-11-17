# Release verification on main, 2026-11-17

Scope: notification behaviour of the release APK on real devices. Installed APK was built from `f3676ee`; `main` `58e1b7b` differs from it in docs only (application source identical).

Devices: Galaxy S10 5G as provider (demo provider1), Pixel 3a API 35 emulator as creator (demo user4), real backend and real Firebase config. Release build, `debuggable=false`.

## Verified
| Item | Result |
|---|---|
| Push path while app is closed | Pass. App taken down with `am kill` (not force-stop). Message sent 11:34:28; logcat shows the process started for a `FirebaseInstanceIdReceiver` broadcast at 11:34:29 and the notification posted at 11:34:31 with no user launch. |
| Tap-through | Pass. Tapping the notification opened `MainActivity` on the conversation with the new message row visible. |
| After logout | Pass. App notifications were 0 after logout. A message sent while the device was logged out produced no push event, no process start and no notification. |
| After account switch | Pass. With the device logged in as a different provider (provider2), a message sent to provider1's conversation produced no push event and no notification. Back as provider1 the message appeared in the chat list. |

## Not verified
- App-side drop of a stale or delayed push: a simulated `c2dm.intent.RECEIVE` broadcast from adb is denied without `com.google.android.c2dm.permission.SEND`. In the checks above the server did not push to the logged-out or switched device, so the app guard was not exercised. It remains covered by unit tests only.
- Photo viewer pinch and multi-page paging: adb input has no multi-touch and only one valid server photo exists.
- Remote CI never ran (GitHub billing limit); all checks were local.

## Observation
- Chat notifications use a generic speech-bubble small icon (`ic_nav_chat`), not the app icon. Tracked as a follow-up.

## Notes
- Test messages `QA_MAIN_TAP_20261117_1`, `QA_MAIN_LOGGEDOUT_20261117_1`, `QA_MAIN_SWITCHED_20261117_1` remain in the demo conversation.
- No application source was changed. Screenshots and raw UI dumps are not committed (they contain demo account and device data).
