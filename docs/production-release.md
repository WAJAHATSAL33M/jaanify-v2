# Jaanify production path: internal testing first

## Release identity
- Existing Android package: com.jaanify.app (do not rename).
- Production Firebase project: jaanify-prod. The local app/google-services.json must match both.
- Use the original registered Android upload keystore. The workstation path provided previously was F:\App\Jaanify-Play-Signing\jaanify-upload.jks; alias jaanify-upload. Check the Play Console Upload key certificate SHA-1 before each build. Do not reset or replace keys to fix a mismatch.
- Play App Signing uses its own distribution certificate; register the Play app signing SHA-1/SHA-256 and relevant local/test fingerprints with Firebase. The upload certificate is not necessarily the certificate on a Play-installed app.
- If no version code has **ever** been uploaded in any track or artifact explorer, previous code = 0, new code = 1. Otherwise enter the actual highest code and a higher new one. Do not guess.
- Build release locally from the script below. No upload or deployment is automated by this repository.

## Firebase and App Check
1. In the intended Firebase project, verify Authentication providers, SMS billing/regions, Google OAuth setup and fingerprints. Download a fresh configuration.
2. Enable the Play Integrity API and configure Android App Check for the verified application and Play signing SHA-256. See https://firebase.google.com/docs/app-check/android/play-integrity-provider/.
3. Release uses the Play Integrity provider. Debug builds may explicitly opt in to the debug provider using the following command on a private **staging** project/device:
   `./gradlew :app:installDebug -PjaanifyDebugAppCheck=true`
   Register the generated token privately in the staging console, never in the repository or chat. The debug provider dependency is excluded from release.
4. Monitor App Check metrics before enforcing existing Firebase products. Enabling enforcement globally could block the existing React/Capacitor app and older clients. Do not do so until every supported client is verified. Native Agora callables already require App Check on the server.
5. Confirm actual deployed rules, indexes, data availability and notification functions with two tester accounts. Never replace production rules or the existing functions wholesale. Review role/ownership constraints and sensitive-data visibility.

## Build from Windows
From the repository root (after inspecting your local changes and pulling master):
```powershell
.\gradlew.bat :app:assembleDebug :shared:testDebugUnitTest
.\scripts\build-android-release.ps1 -PreviousVersionCode 0 -VersionCode 1 -ExpectedUploadSha1 "REPLACE_WITH_PLAY_UPLOAD_SHA1"
```
The example version codes assume no previously uploaded artifacts, and the fingerprint must be replaced with the value displayed in Play Console. The script prompts for passwords rather than storing them in files. The release build verifies the project, package, version and signing certificate. It emits app/build/outputs/bundle/release/app-release.aab and a local SHA-256 checksum; no store upload happens.

## Gate before any public rollout
- [ ] Internal-test AAB installed via Google Play on real devices.
- [ ] Two-account authentication, chat, message visibility and read receipts, notification opt-in/opt-out, background delivery and sign-out.
- [ ] Review privacy/security rules on staging; verify no unauthorized access or leaking hidden chat data.
- [ ] Native Agora RTC engine, ringing alerts, accept/decline, live audio/video, mic/camera permission, network interruption/reconnection, timeout, token refresh, call cleanup and call history verified end-to-end. Rotate the previously shared Agora certificate; store only the replacement in Secret Manager. The isolated callable module is not deployed yet (backend/agora/README.md).
- [ ] Native billing products established in Play Console and App Store Connect as applicable; purchase/restore, server verification, entitlement grant/revocation, cancellation/refund handling and sandbox tests. No fake checkout.
- [ ] Native account deletion and support operational; legal copy and store data-safety declarations reflect real behavior.
- [ ] All promised chat/media/partner features verified; feature gaps clearly marked in internal test builds.
- [ ] iOS: Xcode signed target, native Firebase auth and database, App Check, PushKit/APNs/CallKit, Agora and StoreKit with TestFlight validation.
- [ ] Release approval and rollback/monitoring plan. No public release until these gates are met.

An Android internal-test candidate is not an endorsement of production readiness. Existing production users and data must remain unaffected.
