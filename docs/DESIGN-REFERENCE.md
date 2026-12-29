# Jaanify v2 — design reference

Use the owner's supplied designs as the visual source of truth. Implement in Kotlin/Compose Multiplatform with native Android/iOS integrations; do not embed either website as an app.

## References

- Splash, branding and authentication: https://untitled-2856.ai.studio/
- Signed-in application: https://chatting-app-tech-8656.vercel.app/partner

## Observed main screens

| Screen | Reference route | Required design |
| --- | --- | --- |
| Chats | /chats | Jaanify heading, notifications/settings, collapsible partner card, search, archived and locked chats, self-chat, highlighted partner conversation, system and standard chat rows. |
| Calls | /calls | Jaanify heading, search, All Calls/Missed/Incoming/Outgoing filters, avatar rows with direction, audio/video, timestamp, duration and call action. |
| Partner | /partner | Partner Hub title, settings, Open Couple Space, paired hero, verified status, profile summary and relationship duration, premium feature grid and subscription CTA. |
| Unpaired partner | /partner (empty-state control) | Pink connection hero, add-partner action and username field, feature grid. Do not ship the reference's developer-only empty-state toggle. |
| Profile | /profile | Cover and avatar, camera control, display name, username, copy action, bio, contact/joined/premium stats, partner card, verification, plan and settings actions. |
| Settings | /settings | Account Settings, Privacy & Security, Notification Settings, Subscription & Billing, App Preferences, Help Center. |

Main navigation: Chats, Calls, Partner, Profile in a fixed white bottom navigation bar with magenta selected state. Preserve the reference's original pink-tinted backgrounds, white rounded cards, clean spacing, iconography, and responsive mobile layouts.

Couple Space feature categories: Important Dates, About Partner, Likes & Dislikes, Our Memories, Wishlist, Our Goals, Reminders, Love Notes.

## Implementation requirements

- Use real account and partner data; do not hardcode the reference's sample identities, sample conversation histories, call records, verification or subscription states in the production app.
- Do not bypass authentication or premium access.
- Support empty, loading, error, paired/unpaired, and verified/unverified states.
- Retain Android package identity `com.jaanify.app`; verify iOS bundle identity before release.
- Test Android and iOS screen layouts, keyboard, safe areas, navigation, and accessibility.

## Verification notes

Main routes above were inspected in the live design reference on 2026-12-29. Opening Couple Space displayed “Couple Space authentication is unavailable in this build.” Detailed authenticated Couple Space views still require an authorized usable reference or supplied screenshots/source. Other secondary designs should be checked as each implementation phase begins.

This is a design specification, not an implementation or a claim that all pages have been migrated.
