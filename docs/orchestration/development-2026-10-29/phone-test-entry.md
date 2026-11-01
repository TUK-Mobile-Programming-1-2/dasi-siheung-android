# Phone test entry

Owner: test coordinator. File lease: app/src/debug/AndroidManifest.xml only.
User reports click flashes and account-blocked device testing. Current test source uses FakeAuthRepository and has no successful login destination. Add debug-only launcher alias for existing ProviderPreviewActivity; this opens local fixtures, never authenticates or sends server mutations. Release excludes alias. Click flash remains unverified pending whether feedback is localized ripple or whole-screen flash. No adb device connected at inspection.

Validation: :app:assembleDebug passed (8s); debug merged manifest contains launcher alias, main source manifest does not. Device behavior not run: adb devices empty.
