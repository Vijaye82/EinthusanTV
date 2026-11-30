# EinthusanTV live artwork service

This Cloudflare Worker looks up poster and backdrop paths through TMDB at runtime. The TMDB Read Access Token is stored as a Cloudflare Worker secret and is never sent to the Android app.

## One-time Cloudflare setup

1. Create a free Cloudflare account and open **Workers & Pages**.
2. In Cloudflare, go to **My Profile → API Tokens → Create Token**.
3. Create a custom token with **Account / Workers Scripts / Edit** permission for the account that will host this Worker. Include **Account Settings / Read** if Cloudflare's token builder requests it for account discovery.
4. Copy the API token and find your Cloudflare **Account ID** in the account overview.

## Add the deployment credentials to GitHub

Open the repository's [Actions secrets and variables](https://github.com/Vijaye82/EinthusanTV/settings/secrets/actions).

Add these repository credentials:

- Secret `CLOUDFLARE_API_TOKEN`: the Cloudflare API token from the previous step.
- Variable `CLOUDFLARE_ACCOUNT_ID`: your Cloudflare Account ID.
- Keep the existing secret `TMDB_READ_ACCESS_TOKEN`: the TMDB Read Access Token you already added.

Then open **Actions → Deploy live artwork service → Run workflow**. The workflow installs Wrangler, writes the TMDB token to the Worker as a secret, and deploys the Worker. It does not build the Android APK.

After deployment, copy the `workers.dev` URL printed in the workflow log, normally:
`https://einthusantv-live-artwork.<your-subdomain>.workers.dev`

Add a repository variable named `ARTWORK_SERVICE_BASE_URL` with that URL (no trailing slash). The Android build workflow will pass this URL into the app on its next build.

## Verify the service

Open:
`https://YOUR-WORKER-URL/health`

Expected response:
`{"ok":true,"service":"einthusantv-live-artwork"}`

The app calls GET `/v1/artwork?id=...&title=...&year=...&language=...`. The response contains the catalogue ID and nullable `posterUrl` / `backgroundUrl` fields. The Worker searches TMDB using the movie language locale first and falls back to English when no result is found.

Cloudflare Workers Cache stores successful and no-match responses for 24 hours based on the GET URL. The Worker returns public TMDB image URLs; the Android app loads the images directly through Coil. The current Android integration requests artwork for up to 40 catalogue entries missing a poster or backdrop each time the catalogue is loaded, with four lookups in flight. New titles are picked up on a later catalogue refresh without rebuilding the app.

## Security and production notes

- Never put the TMDB token in app source, Android resources, or a public issue. It is only configured as a Worker secret by the deployment workflow.
- The Worker endpoint is public so TV clients can call it. Configure Cloudflare rate limiting for `/v1/artwork/batch` (for example, 20 requests per minute per IP) and monitor usage before public production use.
- Review TMDB's current attribution and usage requirements and include the required TMDB attribution in the app before public distribution.
- This Worker is separate from the existing Einthusan catalogue service.
