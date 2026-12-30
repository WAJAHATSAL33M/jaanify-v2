# Native Jaanify delivery

This milestone uses Compose Multiplatform for the signed-in UI, with Android Firebase SDKs connecting native screens to the existing Jaanify data model. Native screens do not embed or open the former hosted app.

## Implemented in this milestone
- Native direct conversation list, exact username search, text messages and read receipts, profile editing, call history, partner membership status, and local help/legal screens.
- Android Firebase Cloud Messaging opt-in registration using pushTokens/{uid}/devices/{deviceId}, notification channel, foreground notifications, supported notification tap routing, and permission/opt-out handling.
- Existing Firebase project configuration is supplied locally; no credentials, production rules or Cloud Functions are deployed here.
- Existing attachments are shown as labels only; protected threads remain locked. Call history and partner membership are read-only.

## Remaining production milestones
- Complete chat: image/file/audio upload, secure attachment access, voice recording, reactions, replies, groups, partner messaging, moderation, proper protected-chat unlocking and pagination. Review Firestore rules and indexes on a staging project before production. Use server-side authorization and rate limiting.
- Calls: integrate Android and iOS RTC SDKs using the production calling service and short-lived server-issued tokens. Implement incoming accept/decline, ringing timeout, missed calls, outgoing call lifecycle and real audio/video streams. Android requires permission-aware call notifications, foreground service during ongoing calls and legal OS background execution. iOS requires PushKit/APNs and CallKit integration, native permissions and appropriate entitlements. Do not claim live calls from database history alone.
- Native iOS Firebase authentication, data, device registration and notification delivery; build and test on a Mac with Xcode and a signed iOS target.
- Payments: confirm existing product IDs, prices, entitlements and store account setup. For digital benefits integrate Google Play Billing on Android and StoreKit on iOS, restore/acknowledge transactions and verify purchases server-side; grant benefits only on verified purchase. Never hardcode private payment credentials or create fake checkout success. Test in store sandboxes before production.
- Account deletion must clean up applicable backend data with verified authorization. Support needs a real ticket handling workflow. Review legal copy against approved business policies.
- Notifications depend on actual deployed Cloud Functions, FCM, device permissions and OS delivery; a continuously running background process is not required or guaranteed. Existing backend notification payloads can contain previews; review privacy settings before release. No SMS read permission is needed for Firebase phone sign-in.

## Manual Android QA
1. Use the correct local app/google-services.json, registered package com.jaanify.app and signing certificate fingerprints.
2. Use two authorized test accounts in a staging Firebase project with matching Firestore rules, indexes, and notification functions.
3. Sign in, complete both profiles, search exact username, send a message in each direction, verify timestamps/read receipts, archive and protected visibility.
4. Opt in to notifications, grant system permission, test foreground and background message delivery, tap through to the correct conversation, test opt-out and logout.
5. Confirm offline, permission denied, missing profile and backend failure states; confirm neither account can read the other's private data without valid membership.
6. Confirm supported help routes remain native. Real calling, purchase, media, and iOS tests are release gates for later milestones.

## Agora staging foundation
The separate `backend/agora/` module contains authenticated callable session management and short-lived RTC token issuance. It is not deployed. See its README for Secret Manager, App Check, and remaining client and production requirements.

## Android Agora internal testing milestone
The opt-in debug calling client uses native Agora RTC and Compose screens, authenticated callable signaling, permissions, token renewal, and incoming data-only notification routing. Build with `-PjaanifyNativeCalls=true` and a configured staging Firebase/App Check setup. See backend/agora/README.md. Foreground-only media; no auto-answer, full-screen lock-screen intent or background microphone/camera. WebRTC legacy clients, native call history synchronization, iOS and production deployment are still separate release gates.

## Native push staging milestone
See backend/agora/README.md for the secure native FCM migration, staging deploy, Android notification permission, categories, privacy, local inbox and two-device delivery verification. Use -PjaanifySecurePush=true only after the staging callable registration and triggers are deployed. Production rollout, durable delivery/history, reminders, ongoing background calls and iOS APNs remain release gates.
