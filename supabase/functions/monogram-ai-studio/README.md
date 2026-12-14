# Monogram AI Studio Edge Function (`monogram-ai-studio`)

This Supabase Edge Function proxies all **FLUX 3 Image Klein** (`black-forest-labs/flux-3-image-klein`) image generation, image editing, and **AI-powered Explore** requests so your `NVIDIA_API_KEY` stays 100% hidden on Supabase servers and never ships inside the Android APK.

## One-Time Setup

1. Link your Supabase project (if not already linked):
   ```bash
   supabase link --project-ref <YOUR_SUPABASE_PROJECT_REF>
   ```

2. Store your NVIDIA API key securely as a server-only Supabase secret:
   ```bash
   supabase secrets set NVIDIA_API_KEY=nvapi-your-secret-key
   ```

3. Deploy the Edge Function (`--no-verify-jwt` is used because Monogram authenticates users via its own SHA-256 hashed `user_sessions` table inside the function):
   ```bash
   supabase functions deploy monogram-ai-studio --no-verify-jwt
   ```

Once deployed, the Android app automatically connects to:
`https://<YOUR_SUPABASE_PROJECT_REF>.supabase.co/functions/v1/monogram-ai-studio`
using the active Monogram session token—with zero NVIDIA keys stored anywhere in the app.
