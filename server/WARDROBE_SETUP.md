# Wardrobe setup
1. Create a Supabase project. Apply the migration in supabase/migrations/20261212_wardrobe.sql once.
2. Configure email/password sign-up and verification in Supabase Auth.
3. On Railway configure SUPABASE_URL, SUPABASE_PUBLISHABLE_KEY, SUPABASE_SECRET_KEY (server only), PROLENS_WARDROBE_CREDITS. Existing OPENAI_API_KEY, PROLENS_ENABLE_AI and model settings remain required. Never embed service role credentials in APK.
4. Deploy this branch's server. Test with two accounts. Shared uploads require user opt-in, rights confirmation and manual admin approval (set approved=true only after reviewing the reference). Shared users need an active clothing_access row. To test paid try-on, create a wallet with credits and record the corresponding grant transaction through trusted admin SQL. No live payment integration yet.
5. Review failed/pending generations, orphaned images and expired signed URLs. A crash between reservation and finalization may require manual reconciliation; never blindly retry an AI request. Signed URLs expire after five minutes. Personal portraits are processed on request, not stored in the shared library. Results are saved on device.
6. Before public launch: real billing/webhook verification, per-account rate limits, production auth and account deletion, moderation interface, reconciliation job, security and device testing.

Readiness: GET /v1/account/readiness with the existing private test token as bearer. It returns configuration, Auth, table and bucket checks only; no credentials or data. The database URL is not required by the runtime REST API. Run the SQL migration separately, once, through the Supabase SQL editor.
