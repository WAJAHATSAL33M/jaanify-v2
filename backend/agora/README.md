# Agora native calling: staging foundation

The Agora App ID is a public configuration value. Never place the App Certificate in the Android/iOS client, Git, Gradle properties, screenshots or logs. Rotate any previously shared certificate first. Set the replacement through the Firebase Secret Manager CLI in the staging project:

    firebase functions:secrets:set AGORA_APP_CERTIFICATE --project YOUR_STAGING_PROJECT

Enter it only at the prompt. The App ID is configured by AGORA_APP_ID (defaults to the supplied Jaanify App ID).

This isolated callable module uses App Check and Firebase Auth, server-owned nativeCallSessions/nativeCallLocks, existing direct-thread membership, a 45-second ringing deadline, caller/callee transitions, a two-hour maximum active session and five-minute renewable Agora user-account RTC tokens. All session and lock writes must be denied to client SDKs; review the actual Firestore rules before any deployment. Existing permissive calls documents are intentionally not used to authorize Agora media tokens.

Do not deploy this folder as a replacement for the legacy Cloud Functions source. Integrate as a reviewed, separately named Firebase codebase on staging first, provision App Check in both clients, and use the same regions/config as the callable clients. No Firebase deployment is performed here.

    npm install
    npm test

Remaining: native Agora SDK/client engine and permissions, incoming notifications with call IDs, authenticated discovery of ringing sessions, accept/decline UI, foreground service/CallKit and media controls, reliable background delivery, missed-call cleanup/history integration, privacy/block settings, rate limiting beyond session reservation, token renewal and multi-device/race tests. No actual audio/video or production call is enabled by this module alone.
