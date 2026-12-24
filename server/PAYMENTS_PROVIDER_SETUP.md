# ProLens payment provider rollout
## Purchase AI credits — Google Play Billing
Google Play handles eligible UAE mobile carrier billing (du and e&/Etisalat) and accepted cards. ProLens never sends a carrier-billing request directly, stores card information, or uses Google Pay as a substitute for Play Billing for in-app digital goods.

Prerequisites before testing:
1. Create/complete the Google Play Console developer app, payments profile, and signed internal-test AAB for package com.prolens.ai.
2. Create one-time consumable product IDs: prolens_credits_100, prolens_credits_500, prolens_credits_1000, prolens_credits_5000, prolens_credits_10000. Configure prices/availability and exactly one regular purchase option per SKU. The Android app reads prices from Google Play.
3. Create Play Developer API service account, authorize the required permissions for this app, and put its JSON in Railway as GOOGLE_PLAY_SERVICE_ACCOUNT_JSON — never in Android or Git.
4. Provision a separate test Supabase database with wardrobe foundation and payment foundation migrations, including test-account authentication. Set PROLENS_PAYMENT_TEST_SUPABASE_URL, PROLENS_PAYMENT_TEST_USER_IDS and PROLENS_ENABLE_PLAY_TEST_BILLING for the **test backend only**. Configure Google Play license testers. The verifier rejects real purchases, pending purchases, wrong user identifiers and replay into another account. It grants exactly once and consumes on the server.
5. Before live launch, implement and test live receipt verification, void/refund/revocation reconciliation, customer support and financial reconciliation; use real purchase prices only from Play. Do not switch the test gate to production. Production checkout remains disabled.

Official docs:
- https://support.google.com/googleplay/answer/2651410?co=GENIE.CountryCode%3DAE
- https://developer.android.com/google/play/billing/security

## Payoneer payout pilot
A separate synthetic USD ledger uses explicit test accounts; real earnings and purchased/granted AI credits are never connected to it. Admin-only simulation supports request/reserve, idempotent retry, approve/reject simulation and history. Simulated approval never calls a payment provider. No actual money can leave the app.

On Railway, enable PROLENS_ENABLE_PAYOUT_DEMO=true only with PROLENS_PAYOUT_TEST_USER_IDS set to verified owner UUID and a demo-account record. Default false. In the approved Payoneer Mass Payouts program, request sandbox access; securely add:
- PAYONEER_SANDBOX_PROGRAM_ID
- PAYONEER_SANDBOX_ACCESS_TOKEN (program-authorized OAuth bearer from Payoneer's sandbox; rotate as required).

The server only calls api.sandbox.payoneer.com for registration and status, and Android only opens payouts.sandbox.payoneer.com. Provider onboarding response shape and token renewal must be validated with the Payoneer integration team. Users should not enter live identity/bank information on sandbox pages. Provider credentials never appear in Android, database rows or Git. No actual withdrawal/submission code is enabled.
Live payouts require a separate verified real-earnings ledger, funding and settlement policy, payee KYC/eligibility, explicit admin approval, stable payout references, verified provider status/reconciliation, webhook security and refund/reversal controls. Once verified, fund only the approved corporate Mass Payouts program. No cash-out of AI credits.

Official docs:
- https://www.payoneer.com/developers-docs/mass-payout/mass-payee-onboarding/
- https://www.payoneer.com/developers-docs/mass-payout/mass-submit-payout/
