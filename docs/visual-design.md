# Jaanify native visual baseline

The user-owned design reference is https://chatting-app-tech-8656.vercel.app/partner and its Chats, Calls, Profile and Conversation pages. Native Compose implementations must keep this visual identity on subsequent functionality changes.

- Use the pale rose background, white rounded cards, compact magenta/gray outline icons, original Jaanify logo, and four-tab Chats/Calls/Partner/Profile bottom bar.
- Chats: brand header with bell/settings, collapsible partner card, search, archived and locked chips, rounded list cards and unread counters.
- Calls: Jaanify header, title/subtitle, All Calls/Missed/Incoming/Outgoing, search, call history cards.
- Partner Hub: centered title, couple cover, partner card, two-column Couple Space tile grid on phone widths.
- Profile: cover/avatar, identity overview, partner card, account details, premium area, notifications and settings.
- Conversation: white contact header, voice/video icons, pink chat canvas, compact asymmetric message bubbles and pink send control.
- Preserve live Firebase-backed data, authorization and opt-in call/push functionality. Never copy demonstration names, photos, fake verification, call records, subscriber status, or unsupported action success.
- The original memories.webp cover from the user-owned chatting-app repository is bundled as a local WebP resource and decoded to a native image; gradients are only a loading/error fallback. Authenticated avatar/verification/premium fields still need safe native image loading and backend integration before full visual parity. Unimplemented Couple Space functions explicitly indicate that they are unavailable.

Visual QA: compare each screen on a real phone at normal and larger font sizes; test empty, offline, loading, populated, protected and signed-out states. Check that notifications, navigation, and calls remain functional. No website redirects or WebView.

## Figma handoff and native tokens

Editable design system: https://www.figma.com/design/BwnwHI0WVtXtaBCFs2ZH3J

The Figma board documents 60 states from the Jaanify mobile design specification. It includes both currently implemented screens and proposed workflows; design mockups do not imply backend support. Production uses live data, native resources and existing authorization. In particular, KYC, Couple Space modules, Plus/payment flows and group chat require separate backend implementation and verification. Dark inbox is a design specification, not enabled globally in this native build.

Shared color, type and shape tokens are defined in `JaanifyDesign.kt`; use these for new Compose components. Use minimum 48 dp interaction targets, 12 dp input / 18 dp card / 24 dp sheet radius, responsive scrolling for filter controls, and platform system fonts with scaled sp. The Figma design uses Inter; the native project uses platform fonts until an approved bundled font is added. Preserve original logo and cover art. Avoid adding visual-only success states for pending backend operations.

Before release, build the Android app and iOS target, inspect 320–430 dp widths and large font settings, verify screen reader labels, test current authentication, notifications, and Agora call flows on real devices.

## Native visual QA and packaged assets

- New AI-generated original empty-chat and unpaired-partner art, optimized to 384 × 384 PNGs, is bundled in the common Compose drawable resources. Art appears only for genuine empty conversation states and unpaired accounts; loading, errors, and populated states keep their original data-driven content.
- Original partner/profile cover bytes are preserved in `files/jaanify_memories.webp` and decoded locally without a Base64 step. Existing app logos and launcher assets are unchanged.
- Eleven native tintable XML vector icons in the common drawable resources cover microphone, speaker, camera, flip camera, show/hide password, and answer/end call actions. Existing Canvas and auth mark vectors are retained. Do not use generative raster images for functional icons; original SVG-style vector path geometry is used instead.
- Shared button primitives use 52 dp minimum visual height and 12 dp radius. Text can expand; action cards use 18 dp radius and 1 dp border; call display uses 24 dp radius. Password, reset and policy-link interactions use minimum 48 dp targets.
- The current Figma document could not be rescanned because the Starter plan has reached its MCP limit. These changes were audited against the actual native source, not claimed as a new Figma revision. Run the CI and test populated/empty states, larger fonts, and calls on devices before publishing.
