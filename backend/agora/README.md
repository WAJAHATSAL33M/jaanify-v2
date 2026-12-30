# Agora native calling: isolated staging codebase

Never commit or embed the Agora App Certificate. Rotate the certificate that was previously shared; configure the replacement in the staging Firebase Secret Manager. Public App ID is configured through AGORA_APP_ID (default is the supplied Jaanify app ID); use a separate Agora staging project where possible.

From the repository root, configure and deploy only to an explicitly selected **staging** project with working Firebase Auth, directChats data, App Check and FCM device registrations:
```sh
cd backend/agora
npm install
npm test
cd ../..
firebase functions:secrets:set AGORA_APP_CERTIFICATE --project YOUR_STAGING_PROJECT --config firebase.agora.json
firebase deploy --only functions:native-agora --project YOUR_STAGING_PROJECT --config firebase.agora.json
```
The distinct Firebase codebase avoids replacing existing legacy functions. Verify project selection and deployment plan before accepting any prompt. Do not deploy production or alter rules without reviewing App Check, Firestore authorization and rate limits. Deny all client writes **and reads** to nativeCallSessions, nativeCallLocks and nativeCallRate; the callable server handles all access. Check that no wildcard grants access. App Check must be configured on the staging test app. The device registration collection is the existing pushTokens/{uid}/devices/{id} schema.

The module supports a server-created authenticated direct-call reservation, incoming call discovery through the user's own lock, caller/callee authorization, 45-second ringing deadline, 10-second caller cooldown, active heartbeat lease (both participants must stay in contact), short-lived user-account Agora media tokens and an incoming generic FCM data notification. Neither client can supply the Agora channel name or impersonate another participant. No token exists before acceptance. These functions are not automatically deployed.

## Android test
- Use the staging google-services.json and App Check registration. Use an opt-in private debug build: `./gradlew :app:installDebug -PjaanifyNativeCalls=true -PjaanifyDebugAppCheck=true`. Register the generated private debug App Check token in staging. For a Play-verified debug device, omit the debug provider flag if appropriate. Do not register debug tokens in a public or production app.
- Enable notifications on the receiving device using Jaanify's profile screen. Use two test accounts, establish a direct conversation, and grant microphone/camera only when starting or accepting.
- Voice and video controls appear in direct conversation headers. Open an incoming system notification to see the native accept/decline screen. No background microphone/camera activation.
- Calls are foreground-only in this milestone: leaving the active app ends local media immediately. Ongoing background foreground-service/Telecom integration and CallKit/iOS are not enabled. Both participants need the same native test build; existing WebRTC web clients are not interoperable with these isolated call sessions.
- Verify accept, decline, timeout, end, permissions, mic mute, camera toggle, camera flip, audio routing, media connection, notification tap, loss of network, token renewal, logout, lock expiry and protection. Verify a third account cannot get a token or change the session.
- Backend policy tests do not test Firebase deployment, FCM delivery or native RTC media. Call history still uses legacy call records; production needs history normalization, robust multi-device coordination, scheduled cleanup, privacy/block checks, moderation, and full background call service. Public release disables the calling UI until those tests pass.
