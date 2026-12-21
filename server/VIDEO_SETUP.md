# ProLens AI Video Wardrobe (Kling 4.0 via fal)

This feature is disabled by default. It follows the original clip length; the app compresses the whole recording, not a selected excerpt. It currently accepts clips from 3 to 30 seconds. Longer footage is rejected explicitly until a tested seamless continuation workflow exists.

## Operator setup
1. Apply `supabase/migrations/20261221_video_wardrobe.sql` after the existing wardrobe and marketplace license migrations. It creates service-role-only video jobs and credit reservation/finalization functions. Do not change existing wallet balances.
2. Create a fal API key in the owner's fal dashboard. Put `FAL_KEY` in the Railway Camerapro service's private variables, never in the APK, source repo or chat.
3. Set `PROLENS_VIDEO_CREDITS_PER_SECOND_720P` and `PROLENS_VIDEO_CREDITS_PER_SECOND_1080P` to approved positive commercial rates (credits per rounded-up whole source second). Do not enable with unset rates. Falcon/Kling billing includes both input and output time: as of 2026-12-21, list prices for 720p and 1080p are $0.094 and $0.141 per billed second, respectively. The quote estimates twice the rounded-up input length, with no HDR. Actual account discounts/pricing may differ. Confirm margin against wallet pricing before enabling.
4. Set `PROLENS_VIDEO_TEST_USER_IDS` to a comma-separated list of verified pilot Supabase user UUIDs. An empty list denies all new quotes and generations; do not add public customers until commercial rollout is reviewed. Deploy the tested branch; set `PROLENS_ENABLE_VIDEO_AI=true` only once database migration, key and pricing are verified. Android calls the Railway API with the user's existing Supabase-backed session, never fal directly.

## API
- GET `/v1/video/config`: feature readiness and configured rates.
- POST `/v1/video/quote`: `duration_ms`, `resolution`, `scene`, exactly one of `outfit_id` or `custom_outfit`. Returns wallet credit quote, not a guarantee of provider cost.
- POST `/v1/video/start`: binary MP4 body under 90 MiB; `X-ProLens-Video-Meta` base64 JSON with quote inputs, `job_id` (UUID), `credits` and `rights_confirmed:true`. Backend probes media, validates duration and licenses, then reserves credits once. Uses original audio via `keep_audio=true` and lets the model follow source length.
- GET `/v1/video/status?id=...`: checks only the authenticated user's job, updates state and settles the wallet exactly once.
- GET `/v1/video/history`: latest own jobs for resume.

## Operational cautions
This is an initial gated integration, not a claim of perfect identity or audio fidelity. The user must confirm permission to send footage and garment reference to fal. Input upload uses fal CDN; hosted media may be accessible via its secret URL until provider expiration. Set account CDN retention appropriately; result requests request 24-hour expiration, so users should save completed output promptly. The server deletes temporary source files after processing. Original gallery files are untouched.

`submission_unknown` or stale `submitting` jobs require operator reconciliation with fal request history; do not submit another charge or blindly refund. Provider/status network errors leave the reservation held pending recovery. Current processing settles jobs on status refresh and in a bounded recurring reconciler; operators must monitor stale jobs (especially unknown submissions) before commercial rollout. There is a two-pending-job limit per user. A production media cleanup policy, provider pricing reconciliation, additional traffic controls, network-loss/device codec tests and live provider tests are required before unrestricted release. Do not enable commercial production before these checks.
