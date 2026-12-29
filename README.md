# Jaanify v2

A native rewrite of the existing Jaanify application using Kotlin Multiplatform and Compose Multiplatform. Reference: https://untitled-2856.ai.studio/. The original React/Capacitor app and production backend are unchanged.

## Phase 1 — splash and sign-in foundation

- Shared Jaanify colors, existing logo and native Compose launch/authentication screens for Android and iOS (no WebView).
- Phone number entry, country selection, email login / signup / reset modes, password visibility and local input validation.
- Authenticating against Firebase is not implemented yet. Sign-in actions clearly report this rather than creating fake accounts, sending fake codes, or bypassing authentication.
- Original public terms, privacy, payment and delete-account pages remain accessible.
- Android application ID: `com.jaanify.app`. iOS bundle ID proposed as `com.jaanify.app`; verify before App Store registration.
- Android min SDK 27, compile/target SDK 36. iOS minimum 15.0.
- Kotlin 2.2.21 / Compose Multiplatform 1.9.3 / AGP 8.11.1 / Gradle 8.13 / JDK 17.

## Development setup

1. Install Android Studio, JDK 17 and Android SDK Platform 36.
2. Clone `https://github.com/WAJAHATSAL33M/jaanify-v2.git`.
3. Open the repository root in Android Studio, set Gradle JDK to 17, and sync the Gradle project.
4. Run the `:app` configuration on an emulator or Android phone.

Windows PowerShell:
```powershell
.\gradlew.bat :app:assembleDebug :shared:testDebugUnitTest
```
APK: `app/build/outputs/apk/debug/app-debug.apk`. This is a development build only. A production update must use a version code greater than the latest Play Console release and the registered upload signing key.

### iOS (macOS required)

Use a Mac with Xcode 26.0 and JDK 17. Install XcodeGen from its official distribution (for example, `brew install xcodegen`), then from the repository root:
```sh
cd iosApp
xcodegen generate
open Jaanify.xcodeproj
```
Select a simulator in Xcode and run. The generated project invokes the shared Kotlin framework build before compiling the Swift host. Select the correct Apple development team and verified bundle ID before device signing and TestFlight.

## Remaining phases

1. Connect the existing Firebase project, verify its production schema, implement secure session restore, native email/Google/phone authentication and OTP/profile onboarding.
2. Migrate chats, partner pairing, couple space, audio/video calling and notifications screen by screen.
3. Implement subscriptions, settings, legal and compliance flows; run accessibility, security and device testing.
4. Produce signed APK/AAB and iOS archive with verified store signing.

Never commit private credentials, service-account keys, user information or signing materials. Do not deploy or modify production Firebase rules until reviewed. Native build and visual verification are pending toolchain/device testing.
