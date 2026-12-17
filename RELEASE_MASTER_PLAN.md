# ProLens AI — Master launch and development plan
Recorded 17 December 2026. Working day Friday 18 December 2026, Dubai time.
Target: first stable Google Play internal/closed testing release if eligible. Public launch requires all applicable review and production gates. No real financial transactions or automatic publishing until approved, implemented and tested.

## Current engineering checkpoint
- Branch: creator-lenses-v1. Last verified successful APK: 1.0-rc6.168.1, run 49956365390, commit 0c7308bfd0868dd877e69b5cd893a25f3ce6512a.
- At plan creation, build 173 (run 49957037959, commit ddcf49aeec4cf49b48dc7cbfa30426f7a598c430) was in progress. Recheck CI and actual artifact before installing.
- 24 original live color grades, swipeable rail, intensity, categories and favorites source compiled in build 168.1. Android 12+ live preview; saved JPEG copy. Not facial AR or true hardware HDR.
- Existing camera/HDR/night/portrait, live photo editor, AI styles, wardrobe, email account, wallet dashboard, video recording/teleprompter and social-size exports exist. Physical-device testing remains required.
- Payment, transfer, wardrobe marketplace, outfit license gate and TikTok basic-profile OAuth foundations are staging-only, default disabled. No direct publishing or live billing/payouts.
- Newer premium filter license SQL and staging catalog/purchase API committed. Premium filter store UI, actual premium rendering and enforcement not implemented; migration not applied.
- Existing production database/wallet unchanged by staging work. No separate ProLens staging Supabase project was found.
- All previous detailed implementation items retained in PAYMENTS_IMPLEMENTATION_CHECKLIST.md.

## Full-day agenda (proposed; adjust around prayers and actual blockers)
| Dubai time | Work | Acceptance criterion |
|---|---|---|
| 09:00–10:30 | Application QA | Known-good build selected; major bugs recorded; two phones tested |
| 10:30–12:00 | Google Play preparation | Developer eligibility reviewed, signed AAB path, accurate listing, privacy and account deletion requirements |
| 12:00–13:00 | Filter Store | Free/premium design, stage ownership and preview flow, no public charges |
| 13:00–14:00 | Lunch/prayers | Break |
| 14:00–16:00 | Wallet and marketplace | Staging setup, test accounts, verified credit ledger and transfers if prerequisites met |
| 16:00–17:30 | Social integrations | Meta/TikTok accounts, redirect URLs, authorization and review prerequisites |
| 17:30–19:00 | Video editor foundation | Prioritize import/playback, trim/split/timeline; preserve working recorder |
| 19:00–21:00 | Release validation | CI, security review, device QA, submit eligible internal/closed release if ready |

## P0 — Release gates (do not skip)
- [ ] Freeze candidate source SHA and verify successful APK/AAB build. Never ship a debug APK as production release.
- [ ] Clean install and update; Android permissions, email sign-in/verification/logout, front/rear lens, zoom, exposure/HDR/night, gallery, editing, all 24 lenses, storage, low memory/crashes, original preservation. Samsung + second Android phone.
- [ ] Social export exact dimensions, orientation, fit/crop and receiving app handoff for Instagram, TikTok, Facebook.
- [ ] Check backend HTTPS, auth, secret handling, RLS, storage access, logs, test-token isolation, account deletion inside app and on web, data retention and photo consent. Hide or label unavailable features. No simulated success.
- [ ] Android target API 36 (already configured in source; verify actual AAB), 16 KB native alignment, version code, Play App Signing/upload key, signed release bundle.
- [ ] Google Play Console developer verification, package com.prolens.ai, app access/test login, privacy policy URL, account deletion URL, accurate Data safety, content rating, target audience, permissions declarations, AI generated content reporting/safety requirements as applicable, financial features declaration where applicable.
- [ ] Store title, short/full description, 512x512 icon, 1024x500 feature graphic, actual device screenshots, support email and website.
- [ ] Internal/closed test invitation; if account is subject to new personal developer requirements, 12 opted-in testers continuously for at least 14 days before applying for production access. Confirm actual account status. No guaranteed public launch on Friday.

## P1 — Product/commercial development
### Filter Store
- [ ] Preserve 24 free looks. Add distinct premium and sponsored collections, actual effect preview and strength, approved price list, owned/unowned indicators and My Collection.
- [ ] Staging filter-license SQL/API, atomic debit and permanent entitlement; purchase retry, no duplicate debit, cross-account isolation, transaction history. Premium rendering and access enforcement must be real, not just a locked button.
- [ ] Creator filter uploads/review, original licensed assets, pricing, commission and sponsored campaigns. Proposed 20% marketplace commission not yet approved or implemented.
- [ ] Face-aware beauty, makeup, AR tracking, consent, performance QA; distinguish color grades from true AR.
### Wallet and marketplace
- [ ] Separate staging Supabase/Railway; apply migrations in dependency order: wardrobe, ImageKit, payment foundation, marketplace foundation, marketplace license gate, social OAuth, filter licenses.
- [ ] Play Console merchant profile, five consumable products and license testers; server-only Android Publisher credential; verify purchase, grant once, consume, recovery, pending/cancel/refunds/voided purchases and reconciliation.
- [ ] First real Etisalat AED 9.99 purchase only after live implementation and approval; verify exact credit change and receipt; then du eligible account. Carrier selected by Google Play.
- [ ] Verified recipient picker, transfer limits/fraud, credit provenance, outfit catalog thumbnails, seller price editing, durable idempotency, paid try-on entitlements, reviews/moderation/refunds, marketplace commission.
- [ ] Subscription plans/entitlements and recurring verification; finance admin dashboard; actual earnings separate from nonredeemable AI credits.
- [ ] UAE legal/regulatory assessment, payout provider onboarding, KYC, ledger reservations, reconciliation, bank IBAN payout and eligible debit card only if supported. No ordinary credit card withdrawal. No credit-to-cash conversion.
### Social Studio
- [ ] Instagram professional accounts and eligible Facebook Pages through Meta review; TikTok Login Kit and Content Posting API audit, current scope/redirect configuration.
- [ ] Official OAuth, server encryption, account binding, refresh/revoke/delete, no raw passwords or token exposure. Profile shows connected account.
- [ ] Direct publishing adapters: final platform image preview, caption/hashtags, destination/privacy, AI-content disclosures, explicit approval, temporary media, status/history, duplicate protection. Normal Android sharing as fallback.
### Video Studio
- [ ] Import/playback, trim/split, timeline, undo/redo, aspect ratio, export. Then text/stickers/transitions, sound controls, subtitles, voice enhancement, grading, background cutout, safe-zone guides and social video sharing. Test codec/quality/audio sync and licensed audio.

## Requirements from Waseem (never paste secrets in chat)
- Google Play Console access, account type/verification, legal publisher name, business registration documents if applicable, support email, payment profile and business bank details when requested by Google; upload key generated/kept securely.
- Two Android devices and tester Google accounts; recruit 12–15 reliable testers if closed-test requirement applies.
- Official brand logo, website domain, privacy/support and deletion pages, approved store description and screenshots.
- Separate staging Supabase project and Railway environment; keep production untouched. Existing ImageKit account and approved sample clothing/filter assets.
- Meta developer account/app, eligible Instagram professional account and Facebook Page, TikTok developer account/app. Provider secrets in Railway only.
- Payout-provider merchant/KYC documents and bank details only through approved provider. Confirm pricing, commissions, refund terms and free/paid feature boundary.

## End-of-day decision
GO for internal/closed testing only if release gates met. NO-GO for public release if identity/eligibility, signing, data safety, deletion, privacy, security or core functionality unresolved. Real payments, transfers, payouts and direct posting stay disabled until their own independent gates pass. Record actual completed work, build, blockers and next tasks in this file and the detailed checklist.

## Official references (checked 17 Dec 2026)
- Play target API: https://support.google.com/googleplay/android-developer/answer/11926878
- Testing eligibility: https://support.google.com/googleplay/android-developer/answer/14151465
- App review: https://support.google.com/googleplay/android-developer/answer/9859455
- Account deletion: https://support.google.com/googleplay/android-developer/answer/13327111
- Release tracks: https://support.google.com/googleplay/android-developer/answer/9845334
- TikTok posting: https://developers.tiktok.com/docs/en/content-posting-api-overview
