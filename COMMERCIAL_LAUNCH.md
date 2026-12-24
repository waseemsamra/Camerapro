# ProLens commercial launch configuration — December 2026

These are launch price recommendations, not active Google Play offers. All code in this release is license-test-only; no live money is accepted or disbursed. The verified existing permanent account membership remains untouched.

## Membership
| Plan | Proposed UAE price | Entitlement |
| --- | ---: | --- |
| Free | AED 0 | Local camera, HDR/night and basic editing/filters |
| Pro monthly | AED 19.99/month | Existing paid wardrobe membership; access to eligible separately metered cloud services |
| Pro annual | AED 179.99/year | Identical entitlement; approximately 25% less than 12 monthly payments |

One Google Play subscription product: `prolens_pro`. Two ordinary auto-renewing base plans: `monthly` (P1M) and `annual` (P1Y). No free trial, introductory offer, included AI credits, automatic tier upgrades or premium cloud spending without user confirmation. Prices localized from Google Play; proposed AED labels appear only before the catalog is active. Creator withdrawals and credits are separate.

## AI credit pack proposal
| Product | Credits | Proposed AED |
| --- | ---: | ---: |
| prolens_credits_100 | 100 | 12.99 |
| prolens_credits_500 | 500 | 54.99 |
| prolens_credits_1000 | 1,000 | 99.99 |
| prolens_credits_5000 | 5,000 | 449.99 |
| prolens_credits_10000 | 10,000 | 849.99 |

Proposed launch metering: still outfit generation 40 credits, 720p video 20 credits per rounded-up source second, 1080p video 30 credits per rounded-up source second. These rates are proposals, not activated changes to the existing test environment or current generation quote. Existing rate configuration remains unchanged. Validate real provider invoice costs, measured image cost distributions, source/output duration, taxes and service fees before switching the rates. No unlimited cloud generation in retail plans.

### Unit economics (illustrative, not forecast)
Kling edit list prices: USD 0.094 / 720p billable second and USD 0.141 / 1080p billable second, minimum of 2x output duration, typically input plus output. For a 10s source and 10s output at 720p, estimated provider cost USD 1.88 (approximately AED 6.90); 1080p USD 2.82 (approximately AED 10.35). At the most discounted credit pack, 200 credits yield AED 17 gross and 300 yield AED 25.50 gross. Stress-test with 30% marketplace fee and 5% tax-inclusive price haircut gives about AED 11.33 and AED 17 net before provider, hosting, refunds and support. Rough contribution AED 4.43 and AED 6.65 respectively under these assumptions. Actual billing can differ and margin is not guaranteed. Google Play lists a 15% service fee for auto-renewing subscriptions; credit pack fees depend on program. Confirm applicable UAE tax treatment and platform fees with finance.

## Sandbox setup
1. Google Play Console app setup, payments profile, signed internal-test AAB, service account authorized for product/subscriptions API. Activate the subscription product and base plans, ensure license-test account(s), configure local prices.
2. Apply the existing wardrobe + payment migrations and `supabase/staging/play_subscription_test.sql` only to a completely separate test project. The test migration includes service-role-only receipt hashes, replay/cross-account controls, linked-token retirement, manual membership preservation, and a test-owned entitlement projection. It must be executed and integration-tested on the staging database before checkout can run. DO NOT apply it to production.
3. Existing test gate: `PROLENS_ENABLE_PLAY_TEST_BILLING=true`, `PROLENS_PAYMENT_TEST_SUPABASE_URL`, `PROLENS_PAYMENT_TEST_USER_IDS`, `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`. Additional gate `PROLENS_ENABLE_PLAY_TEST_SUBSCRIPTIONS=true` only after staging migration and Play license testing. Never store credentials in Git or the APK.
4. Test subscription new purchase, restore on opening plans, repeated receipt, wrong account, pending, cancelled-with-unexpired period, grace, account hold, expiry, linked-token replacement, acknowledge failure/retry, refunds and tests across account switches. Server requires Google testPurchase, product/base plan, exact account digest and valid entitlement. Entitlement is recorded before acknowledgement; no consumption or AI credit grant.
5. Live launch requires RTDN topic + authenticated webhook processing and durable encrypted provider token storage for background reconciliation, revocation/refund and renewal handling, recovery tests, signed release, consumer terms and pricing confirmation. In this release restore/verification runs when the license tester opens the plans page; no background Google refresh exists. Real subscription activation, live purchases and real provider payouts remain disabled.

Sources:
- https://support.google.com/googleplay/android-developer/answer/112622
- https://developer.android.com/google/play/billing/lifecycle/subscriptions
- https://developers.google.com/android-publisher/api-ref/rest/v3/purchases.subscriptionsv2
- https://fal.ai/models/kling/v4/video-to-video/edit
