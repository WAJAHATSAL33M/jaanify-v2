# Jaanify native visual baseline

The user-owned design reference is https://chatting-app-tech-8656.vercel.app/partner and its Chats, Calls, Profile and Conversation pages. Native Compose implementations must keep this visual identity on subsequent functionality changes.

- Use the pale rose background, white rounded cards, compact magenta/gray outline icons, original Jaanify logo, and four-tab Chats/Calls/Partner/Profile bottom bar.
- Chats: brand header with bell/settings, collapsible partner card, search, archived and locked chips, rounded list cards and unread counters.
- Calls: Jaanify header, title/subtitle, All Calls/Missed/Incoming/Outgoing, search, call history cards.
- Partner Hub: centered title, couple cover, partner card, two-column Couple Space tile grid on phone widths.
- Profile: cover/avatar, identity overview, partner card, account details, premium area, notifications and settings.
- Conversation: white contact header, voice/video icons, pink chat canvas, compact asymmetric message bubbles and pink send control.
- Preserve live Firebase-backed data, authorization and opt-in call/push functionality. Never copy demonstration names, photos, fake verification, call records, subscriber status, or unsupported action success.
- The original memories.webp cover from the user-owned chatting-app repository is bundled as a local base64 resource and decoded to a native image; gradients are only a loading/error fallback. Authenticated avatar/verification/premium fields still need safe native image loading and backend integration before full visual parity. Unimplemented Couple Space functions explicitly indicate that they are unavailable.

Visual QA: compare each screen on a real phone at normal and larger font sizes; test empty, offline, loading, populated, protected and signed-out states. Check that notifications, navigation, and calls remain functional. No website redirects or WebView.
