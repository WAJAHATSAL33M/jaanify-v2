# Jaanify v2

Native Android and iOS application built with Kotlin Multiplatform and Compose Multiplatform. This is a separate rewrite of the existing Jaanify app; the original repository remains unchanged.

## Migration goals

- Share UI, business logic and domain models across mobile platforms.
- Preserve Android application ID `com.jaanify.app` and existing release signing continuity.
- Reuse the existing Firebase data model and authentication only after compatibility and security validation.
- Migrate chat, partner pairing, couple space, calling, notifications, subscriptions, account settings and compliance flows incrementally.
- Never commit signing keys, service-account credentials, API secrets, or user data.

## Status

Repository initialized. Kotlin project scaffolding, integration, device testing and release signing are subsequent development steps. No production deployment or database changes have been performed.
