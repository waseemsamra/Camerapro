# ProLens commercial-release use cases — QA protocol
Baseline: validated build 189, source b3d795c3221dbe24e4290525f1c9a861ea7e55ba. QA source branch: qa-use-cases-v1. No production changes or provider charges are authorized by this test plan.

## Executable Android regression suite (9 use cases)
The AndroidJUnitRunner suite uses an Android 35 emulator with generated media and a reserved `https://qa.invalid` account base URL. Passing the emulator suite does not establish Samsung camera quality or remote service readiness. Test evidence: [Android use-case CI](https://github.com/waseemsamra/Camerapro/actions/runs/51461173099). The current CI run is the authority for actual results; do not mark a case passed because it exists in source.

| ID | Actor and scenario | Expected evidence |
|---|---|---|
| QA01 | Guest evaluates all 24 live look recipes with a generated image at 0% and 100% | Exact dimensions; neutral zero strength; non-original effects change pixels; source unchanged |
| QA02 | Guest renders each of 14 photo studio looks, writes and reopens a gallery copy | Original unchanged, readable saved JPEG with exact dimensions |
| QA03 | User attempts premium effect with missing ownership, wrong ID, non-test recipe and invalid intensity, then authorized recipe | Every invalid variant rejects; licensed test recipe renders an actual copy |
| QA04 | Creator exports synthetic photo for Instagram/TikTok/Facebook aspect ratios using fit and crop | Requested pixel sizes; padding with fit, full center image with crop; source unchanged |
| QA05 | Camera user supplies 5 aligned night samples after a reference and a mismatched-size frame | Mismatched frame rejected; six valid identical frames accepted; original preserved |
| QA06 | HDR bracket absent; photo portrait enhancement | Safe single-frame fallback, valid tone map and portrait copy, original unchanged |
| QA07 | First launch, blank email, guest navigation, camera controls | Login validation blocks blank account; guest may open camera without tokens; shutter/flip/video/grid visible |
| QA08 | Guest selects natural camera, captures emulated scene, opens photo studio | Newly saved readable JPEG, editor ready and Save copy enabled |
| QA09 | Creator enters synthetic script, advances shot plan, records a short silent MP4, returns to camera | Script active, shot plan advances, actual saved MP4 duration >1 second, video track present |

## Backend automated regression (47 cases)
Build 189 GitHub Actions and local rerun pass all 47 cases. They include server-side auth/allowlists, premium filter entitlements and price mismatch, wallet/purchase rejection & verification with mocks, social OAuth replay and recipient gating, complete video MP4 validation with real synthetic H.264/AAC fixtures, quote mismatch, upload failures, duplicate-job rejection, provider timeout handling, and credit settlement with mocked provider and database. These are not live billing or real FAL generations.

## Physical device and live integration acceptance tests
All are P0 for the feature concerned; mark pass only after observing the stated evidence. Use two Android phones including the owner's Galaxy S25 Ultra. Keep real charges, external publishing and public rollouts disabled until approved.
| ID | Use case | Expected evidence | Initial disposition |
|---|---|---|---|
| DEV01 | Fresh install, deny permissions, grant later, offline/online transition, app update | No crash; permission guidance; data preserved | Device pending |
| DEV02 | Email signup, verification link, login, relaunch, session refresh, sign-out | No localhost redirect; no developer-token dialog; wrong credentials rejected; account restored securely | Live account QA pending |
| DEV03 | Rear/front camera, pinch zoom, supported lens chips, capture and gallery import | Correct actual lens selection, no black preview, readable unmodified original | Device pending |
| DEV04 | Natural, HDR, Super Night, Ultra HDR, portrait, auto/AI Director in daylight and low light | Frames/quality reviewed, face preserved, no red tint, accurate fallback when unsupported | Device pending |
| DEV05 | Beauty director auto capture, retain original and natural retouch | Manual shutter always available, no unexpected repeat capture or distortion | Device pending |
| DEV06 | Local lens rail, intensity, favorites, edit/save/reopen | UI matches effect, persists chosen favorites, original unchanged | Device pending |
| DEV07 | Record with audio, silent, pause/resume, camera flip; private teleprompter and share | Valid MP4, synchronized sound, correct orientation and duration | Device pending |
| DEV08 | Share prepared photo or video using Android sharing to social apps | Correct media, dimensions and receiving app handoff; no auto-post | Device pending |
| LIVE01 | Account wallet/history and wardrobe upload & library privacy | Correct own balances, catalog authorization, no cross-account access, original retained | Live account QA pending |
| LIVE02 | Authorized AI photo style and wardrobe try-on | Fresh session without raw token, consent, accurate result, exact credit ledger | Paid test requires account/credit approval |
| LIVE03 | Authorized 3–30s AI wardrobe video, full clip, consent, network loss, retry, history, save | Duration/audio/identity quality verified; single charge or correct refund; original preserved | Paid test requires owner approval |
| LIVE04 | Premium filters and marketplace test-only purchase | Staging license returned, effect renders, duplicate protection; no production bill | Staging environment required |
| LIVE05 | Play Billing internal test purchase and pending/cancel/refund | Server verification, one credit grant, no duplicate grant, reconciliation | Play developer setup and staging required |
| LIVE06 | Direct social posting / creator earnings & payout | Disabled until separate authorized provider onboarding and review | Not commercially released |
| PLAY01 | Signed AAB, 16 KB runtime test, privacy policy, data safety, account deletion and Play review | Approved signed upload key, actual device results and accurate listing | AAB build and static 16 KB passed; signing key, device runtime and review outstanding |

## Release decision
No-go for public release while physical QA, paid provider QA, signing, privacy/deletion or Play review is unresolved. Do not call an implemented but unverified function working. No production deployment was made from the QA branch.

## Live production API smoke test — 24 December 2026, Dubai time (16/16 PASS)
Anonymous HTTPS requests to the existing Railway production endpoint. No authentication credentials, real account data, media uploads, paid generations, purchase tokens or wallet transfers were sent. Negative POST cases use intentionally invalid payloads that must be rejected before mutation. These checks verify live reachability and rejection, not successful authenticated workflows.

| Case | Method / route | Expected and observed |
|---|---|---|
| API01 | GET /health | 200, status ok, AI enabled |
| API02 | GET /v1/account/summary | 401 |
| API03 | GET /v1/account/readiness | 401 |
| API04 | GET /v1/style/account/status | 401 |
| API05 | GET /v1/video/config | 401 |
| API06 | GET /v1/video/history | 401 |
| API07 | GET /v1/filters/catalog | 401 |
| API08 | GET /v1/payments/config | 401 |
| API09 | GET /v1/market/config | 401 |
| API10 | GET /v1/social/status | 401 |
| API11 | POST /v1/account/login, invalid blank credentials | 400 |
| API12 | POST /v1/video/quote, no session | 401 |
| API13 | POST /v1/wardrobe/add, no session | 401 |
| API14 | POST /v1/filters/buy, no session | 401 |
| API15 | POST /v1/payments/verify, no session | 401 |
| API16 | POST /v1/market/transfer, no session | 401 |
