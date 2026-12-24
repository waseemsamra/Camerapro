# ProLens AI — Payments & Wallet master checklist
Status recorded: 2026-12-17. Working branch: marketplace-foundation-v1.
Do not enable real charges or payouts from this branch. Test wallet credits are not cash.

## Source implementation
- [x] Existing AI credit balance and append-only transaction history (Supabase).
- [x] Premium wallet: purchase screen, transaction history, separate creator earnings and payout information.
- [x] Five consumable Google Play product IDs and localized prices from Play.
- [x] Google Play test checkout, pending/cancel handling, account binding and purchase recovery.
- [x] Server verification of purchase state, test status, product, quantity and matching obfuscated account ID.
- [x] Atomic credit grant and transaction insert keyed by SHA-256 purchase token; consume only after grant.
- [x] Separate creator earnings table foundation; payout endpoint deliberately returns unavailable.
- [x] Test-only flag, tester allowlist, separate staging project requirement and production database block.
- [x] Build 151.1 compiled successfully, including the original payment backend unit tests.
- [ ] Verify latest build, actual Google Play license testing and Supabase concurrency behavior.
- [ ] Add automated database integration tests and payment reconciliation / retry operations.

## IMPLEMENTATION REQUIRED — Google Play Console and Railway
1. Create/verify Google Play developer and merchant accounts, agreements and payment profile.
2. Register com.prolens.ai, use Play App Signing, upload signed AAB to internal test track.
3. Create one ordinary consumable purchase option per product, quantity one, no preorder or rental:
   - prolens_credits_100 — proposed AED 12.99
   - prolens_credits_500 — proposed AED 54.99
   - prolens_credits_1000 — proposed AED 99.99
   - prolens_credits_5000 — proposed AED 449.99
   - prolens_credits_10000 — proposed AED 849.99
   Prices are proposals; validate AI costs, platform fees and tax before publication.
4. Create a separate Supabase staging project, apply base wardrobe migrations then payment foundation migration. Verify grants, RLS and duplicate-token behavior. Do not apply or enable test billing in production.
5. Create a Google Cloud service account with minimum necessary Android Publisher API and Play Console permissions. Store credential JSON only in staging Railway secret variable GOOGLE_PLAY_SERVICE_ACCOUNT_JSON.
6. Deploy staging Railway backend from this branch. Set SUPABASE_URL and matching PROLENS_PAYMENT_TEST_SUPABASE_URL, staging Supabase keys, PROLENS_PAYMENT_TEST_USER_IDS (explicit staging auth user UUID allowlist), and only then PROLENS_ENABLE_PLAY_TEST_BILLING=true.
7. Configure staging Android build endpoint (PROLENS_ACCOUNT_BASE_URL). Sign and install through internal Play track. Add license testers, including the selected Google account on Waseem's phone.
8. Test using Google Play test instruments only: approved, declined, pending, canceled, already owned, retries, account switch, network loss, repeated token, consumed token, insufficient credits, transaction history and balance refresh.
9. Test refunds/voids and chargebacks: IMPLEMENTATION REQUIRED — real-time developer notifications, Voided Purchases API, reconciliation, compensating entries, disputed balances, fraud controls and alerting. Do not enable live billing before this is implemented and reviewed.
10. Live billing: IMPLEMENTATION REQUIRED — separate production configuration and audited real purchase grant policy; current server and SQL intentionally accept only license-test purchases.
11. First real transaction only after live readiness: buy smallest package with eligible Etisalat billing, verify Play receipt and exact credit change, then test du on an eligible account. Carrier billing and cards are chosen in Google's checkout, not forced by ProLens. No direct telecom agreement is assumed.

## IMPLEMENTATION REQUIRED — memberships and marketplace
- [x] Proposed Pro monthly AED 19.99 and annual AED 179.99; no included cloud credits. See COMMERCIAL_LAUNCH.md.
- [x] License-test source: native subscription product/base plans, restore, server verification and staged test entitlement projection.\n- [ ] Run against separate test database and Play Console; implement live RTDN, renewal, cancellation, expiry and refund reconciliation before accepting actual subscriptions.
- [ ] Move paid cloud style generation off private test token onto authenticated credits; retain local free editing.
- [ ] Define creator commissions, approved earnings sources, refunds/chargeback holds, fees and terms. No conversion of credits to cash.
- [ ] Build finance admin with role-based access, audited actions, reconciliations, receipts and reporting.

## IMPLEMENTATION REQUIRED — creator withdrawals
- [ ] Confirm business/legal/regulatory treatment, payout-provider approval and UAE onboarding requirements.
- [ ] Select supported provider and obtain sandbox/production credentials. Provider-hosted KYC and bank onboarding; never collect raw card/CVV or bank passwords in the app.
- [ ] Implement separate immutable AED money ledger in fils, eligible earnings, held/available/reserved balances, atomic withdrawal reservation, request idempotency and approval controls.
- [ ] Implement verified bank payout (IBAN), provider transfer identifiers, signed webhook verification and reconciliation; support failure/reversal and release reservations.
- [ ] Only expose debit-card payout if provider explicitly supports eligible UAE cards. Credit cards are for purchases/eligible refunds, not ordinary cash withdrawals.
- [ ] Implement payout history, receipts, admin approvals, limits, minimum amounts, fees and account verification.
- [ ] Test duplicate requests, race conditions, negative balances, insufficient funds, provider timeouts, webhook replay, failed payouts and reversals.
- [ ] Obtain security and compliance review; activate real payouts only after all gates pass.

## Production release gates
- [ ] Validate UI on Samsung and other Android devices, accessibility, payment disclosures, account recovery, privacy policy and terms.
- [ ] Verify signed Android release, backend health, backups, RLS, role grants, secrets handling, monitoring and audit trails.
- [ ] No live charge or payout until all relevant gates are satisfied.

## Marketplace and user-to-user credit transfers
- [x] Source draft: approved outfit owner can set a credit price; buyer sees listing and can purchase one digital license.
- [x] Source draft: internal credit transfer with atomic wallet updates, paired event record, request idempotency, recipient and balance checks.
- [x] Source draft: authenticated staging APIs and explicit allowlist; live environment disabled.
- [ ] IMPLEMENTATION REQUIRED: stage and test migration, role permissions, concurrent transfers, duplicate requests, changed prices, approved listing access and insufficient credits.
- [ ] IMPLEMENTATION REQUIRED: user-facing recipient lookup with verified identity, confirmation, limits, abuse monitoring and blocking.
- [x] Source draft: Android staging marketplace, transfer by test UUID, seller price form and test license purchase confirmation.
- [ ] IMPLEMENTATION REQUIRED: production recipient/outfit pickers, visual marketplace catalogue, unified transaction history, durable retry recovery and on-device testing.
- [ ] IMPLEMENTATION REQUIRED: enforce purchased licenses in wardrobe generation and access policies, preserve purchased access on listing removal, support rights disputes, content moderation and refunds. Existing wardrobe is not yet paywalled by marketplace licenses.
- [ ] IMPLEMENTATION REQUIRED: decide commission model (no commission in staging), provenance of paid/promotional/earned credits, transfer restrictions, creator earnings and cash payout accounting. Never convert test or AI credits to cash.
- [ ] IMPLEMENTATION REQUIRED: confirm Google Play digital goods and peer-to-peer payment rules and UAE legal treatment before activating live transfers. Physical clothing sales are a separate commerce flow.

## Social Studio — platform preview and sharing
- [x] Source: select Instagram, TikTok or Facebook; automatically load recommended format and refresh preview.
- [x] Source: exact-size JPEG presets for portrait, square, vertical stories/photo posts and Facebook landscape; fit or center-crop choice, original retained.
- [x] Source: share AI result or render current photo editor adjustments before opening Social Studio.
- [x] Source: Android image sharing to selected app when supported, with system share fallback and gallery save.
- [ ] IMPLEMENTATION REQUIRED: verify build, exact output dimensions, framing and image orientation on Samsung; test installed Instagram/TikTok/Facebook versions and fallback. Receiving apps control actual posting, compression and any further crop.
- [ ] Future: optional manual crop positioning, safe-zone overlays, video/reel export and official authenticated publishing APIs; no automatic publishing currently.

## Connected social accounts — explicit authorization
- [x] Source: user dashboard includes Connected social accounts settings with platform-specific readiness states. Connect controls disabled until official integrations exist. Ordinary Android sharing remains available without OAuth.
- [ ] IMPLEMENTATION REQUIRED: register Meta and TikTok developer apps; configure verified HTTPS redirect domains, privacy policy, deletion/revocation endpoints and provider review. Instagram professional account eligibility, Facebook Page permissions and TikTok Content Posting API approval/audit.
- [ ] IMPLEMENTATION REQUIRED: Railway OAuth start/callback using authenticated ProLens user binding, short-lived one-time state, PKCE where supported/required, exact redirect allowlist and server-side token exchange. No passwords, raw tokens or client secrets in Android, URLs, logs or Git.
- [ ] IMPLEMENTATION REQUIRED: server-only encrypted token storage, key rotation, strict ownership checks, minimum scopes, refresh/expiry handling, unlink/revoke and account deletion. No token fields exposed to mobile clients.
- [ ] IMPLEMENTATION REQUIRED: show verified username/Page, scopes and expiry in profile, connect/reconnect/disconnect controls, consent and account selection.
- [ ] IMPLEMENTATION REQUIRED: explicit post preview, caption, target, privacy selection and confirmation; handle AI-content disclosures per platform rules. Temporary media hosting on verified domain, limited retention, provider status polling, no duplicate posts, no silent publishing.
- [ ] IMPLEMENTATION REQUIRED: test OAuth cancellation, state replay, wrong user, token expiry, revoked access, multiple accounts, app review restrictions, upload failure and platform-specific format eligibility. Personal Facebook timelines and ineligible Instagram accounts use ordinary share flow.

## Follow-up implementation — marketplace usability and TikTok authorization
- [x] Source: allowlisted test recipient chooser, approved outfit picker, separate marketplace transaction history.
- [x] Source: staging SQL generation gate checks paid outfit licenses; delisting does not invalidate a purchased license, subject to membership and outfit approval. Apply after marketplace foundation, before enabling staging marketplace. Not applied to production.
- [x] Source: TikTok official web OAuth basic-profile consent flow, one-time hashed state, expiry, encrypted server-only tokens, account status and explicit disconnect. Provider integration remains disabled by default. This does not authorize direct content publishing.
- [x] Source: automated mocked tests for default disabled state, callback replay, secret redaction, recipient allowlist and rejected transfer; CI includes both test suites.
- [ ] IMPLEMENTATION REQUIRED: dedicated staging Supabase project (only production camer­a­pro was found); apply base and staged migrations in dependency order (wardrobe, imagekit, payment foundation, marketplace foundation, marketplace license gate, social OAuth). Test all database operations and provider callbacks.
- [ ] IMPLEMENTATION REQUIRED: TikTok developer app Web Login Kit, registered HTTPS callback /v1/social/callback/tiktok, explicit staging tester IDs, Fernet encryption key, Railway secrets and feature flag; test consent and revocation. Token refresh/rotation and provider deauthorization/account deletion lifecycle remain outstanding.
- [ ] IMPLEMENTATION REQUIRED: Meta Instagram and Facebook authorization, page selection, TikTok publishing scope and audit, all direct publishing adapters, media storage and publication confirmation. Ordinary Android share remains available.
- [ ] IMPLEMENTATION REQUIRED: production transfer restrictions, verified recipient handles, visual marketplace, durable request recovery, refunds and moderation, credit commission and separate real-money earnings model. Do not enable money operations before review.
- [ ] IMPLEMENTATION REQUIRED: live billing, subscriptions, payout provider and merchant onboarding, chargeback reconciliation, finance admin and bank/debit payout implementation. No actual financial services have been activated.

## Creator Lenses and Video Studio (Snapchat / Instagram Edits references)
- [x] Source: 24 original photo color presets, live preview strength, swipeable lens rail, categories and local favorites. Saved JPEG uses matching color matrix and retains original. Android 12+ live preview; RAW/Ultra HDR excluded.
- [ ] IMPLEMENTATION REQUIRED: compile and test on device, including camera preview vs saved color consistency, gallery selection and performance.
- [ ] Next: richer thumbnail previews, face-aware retouch and makeup, facial landmark AR effects, stickers and original/rights-cleared brand lenses. Current presets are color grades, not face-tracking AR or true HDR capture.
- [ ] Next: video editor with import, playback, trim/split, timeline, undo/redo, crop, transform, overlays, audio controls, transitions, caption tracks, speech transcription, voice enhancement, filters and final export. Existing video capture/teleprompter remains unchanged.
- [ ] Next: verified audio rights, user-controlled beauty, local or consented transcription, accessible caption styles and export testing. No sponsored assets or third-party lens code copied.
