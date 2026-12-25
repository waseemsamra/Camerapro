# ProLens AI — commercial beta candidate

Target: closed/internal Google Play beta, not public production release. Free install; local camera and editor remain usable without an account. Live subscriptions, AI-credit purchases, cash withdrawals and marketplace transactions remain disabled. Cloud image transformations retain the owner-only server allowlist; paid video remains private beta. Do not advertise universal paid cloud availability.

## Candidate changes
- Open the camera after the welcome animation. Sign in only for authenticated cloud/account functions.
- Display 50 cloud style metadata entries with six categories, search and local favorites; all 13 local color finishes and live editor are available without paying. These are catalog descriptions, not verified generated before/after samples.
- Show Free / proposed Pro monthly AED 19.99 / Pro annual AED 179.99. Cloud services use separate credits. Credit pack estimates remain proposals (100 / 500 / 1000 / 5000 / 10000).
- Google Play subscription UI uses the isolated license-test config, exact product and ordinary monthly/annual base plans, account-bound purchase receipt verification and restore on re-opening. No live billing flag, no direct telco/card checkout, no automatic upgrade, no AI credits included. Existing test-only credit wallet verifier stays unchanged.
- Build Android debug APK and an **unsigned validation AAB** on the commercial branch; check 16 KB native alignment. Do not upload an unsigned or debug build to Play.

## Store listing draft (internal beta)
Title: ProLens AI
Short description: Creative camera, natural photo editing and AI style studio.
Full description: Capture your next creation with ProLens AI. Explore camera modes, on-device color looks and photo editing with original preservation. Browse the AI style collection and discover wardrobe and creator tools. Local camera and editing are free; some cloud features require an account and are limited to approved beta testers. Pro memberships and AI credits are planned; checkout is disabled except in isolated licensed testing. AI results may differ from the original photo. Availability depends on device and account.

## Acceptance checks before uploading
1. Install the new APK on the Samsung and another Android phone: launch without login, camera/shutter/HDR/night, back/cancel, sign-in and sign-out, bottom safe areas, offline local editing, originals preserved.
2. Browse all 50 cloud catalog rows, test search/category/favorites and all 13 local finishes. For owner cloud test, get consent and test real outputs; prevent non-allowlisted users from generating. No promise of preview results or identity perfection.
3. Read Free/Pro cards and five credit packs, verify locked checkout on the production service. Test Google Play subscriptions and credit purchases only using the staging service and database with approved test accounts, license-test payment methods and provider verification.
4. Prepare account access/review information, privacy policy, data deletion flow and URL, accurate data safety answers, support contact and actual store screenshots. Obtain developer verification, Play Console app configuration and payments profile. These are not completed by source changes.
5. Create/securely retain an upload keystore for the publisher (never commit credentials). To build a signed release, set all four local environment variables from a secure secret store: PROLENS_UPLOAD_KEYSTORE_PATH, PROLENS_UPLOAD_STORE_PASSWORD, PROLENS_UPLOAD_KEY_ALIAS, PROLENS_UPLOAD_KEY_PASSWORD. Run gradle :app:bundleRelease --no-daemon. Verify signature and package; retain key backup securely. CI validation deliberately builds unsigned.
6. Set up a separate staging database/backend and Play license testers; execute and verify staging migrations with no production entitlements changed. Confirm refund, renewal, expiration, pending, account mismatch, replay and restore behavior. Do not enable live payment or cash payout until independent operational and reconciliation tests pass.

The app is not submitted to Google Play by this commit. Closed testing requires a suitable signed bundle and verified console setup. The public launch and real revenue remain separate decisions.
