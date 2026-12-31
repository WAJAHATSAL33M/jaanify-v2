# Complimentary launch access

Available native Android Couple Space tools are free during launch. No payment is requested and no synthetic Google Play purchase or paid entitlement is recorded.

For accounts with an existing active mutual partner connection, Important Dates, written Memories, Wishlist, Goals and Love Notes now read and create entries in the original member-scoped Firestore couple collections. Wishlist and Goals support marking items complete. The server's existing active-membership rules remain the authority; writes re-check membership and active relationship in a Firestore transaction. Notes remain append-only as required by the existing rules.

The native app does not yet implement new partner pairing, media uploads, private Likes & Dislikes forms, reminder scheduling, identity verification, Google Play Billing or iOS Firebase integration. These are not implied by complimentary launch access. The list currently displays the latest 100 entries per section.

Before public release, validate against the actual deployed Firestore rules with two linked test accounts; confirm data appears for both, write denial for an unrelated third account, safe behavior on disconnect and account switch, date validation, offline UI and completion updates. Do not loosen privacy/access rules to make launch features free. No production rules, payments or account records were changed by this code update. Existing subscriptions remain separate. To restore paid access later, implement a verified server-side entitlement policy before any purchase flow, without overriding real Play purchases.
