# frantiqo's DonutSMP Mod

Client-side Fabric mod for Minecraft 26.3.

## Existing features retained
- Market sale history, craft/smelt ranking, order flips and flip tracking
- Balance HUD and local profit tracking
- Item order tracking
- Twitch/game-chat free giveaway entries
- DonutSMP API-backed market data

## Changes in 1.2.0
- `k`, `m`, `b` and `t` suffix parsing for price/limit fields (also accepts decimal comma)
- Higher-contrast menu, buttons and HUD panels
- Auction duration is configurable (5–600 seconds)
- Optional manually entered auction worth; blank uses market history as fallback
- Incoming payments during an active auction update the leading bidder/value; `!bid` is no longer used (any incoming payment during an active auction counts as a bid, so close the auction before unrelated payments)
- Free-only giveaway has a configurable timer, case-insensitive duplicate-entry protection, automatic closing and automatic winner selection; it does not require or accept paid entries
- Buy Protection has a configurable threshold and either same-item (same slot, item fingerprint and price) double-click or confirmation-popup mode
- Payment Protection has a separate incoming-payment popup threshold
- Listing clicks are allowed through when the hovered tooltip explicitly identifies the current player as seller/owner
- Mod display name and project artifact renamed to `frantiqo's DonutSMP Mod`

## Build

Requires Java 25 and Gradle 9.6.0 (the versions used by the GitHub Actions workflow).

```sh
gradle build
```

The built mod jar is created in `build/libs/`.

## Verification status
- Source review and packaging completed; a live Minecraft/DonutSMP test has not been performed.
- A local build could not be run in the current environment because it has Java 21 but the project targets Java 25, Gradle is not installed, and external downloads are unavailable.

## Notes
- The mod id remains `donuthelper` so existing Fabric configs and integrations are not needlessly broken.
- The Minecraft skin icon is not bundled yet: an exact skin PNG for the `frantiqo` account is needed to avoid shipping an incorrect avatar.
- The API endpoints and DonutSMP chat formats are external dependencies and must be verified on the live server.
