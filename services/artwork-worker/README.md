# EinthusanTV live artwork service

This Cloudflare Worker looks up poster and backdrop paths through TMDB at runtime. The TMDB Read Access Token is stored as a Worker secret and is never sent to the Android app.

## Deploy

1. Create a Cloudflare account and open **Workers & Pages**.
2. Install Node.js and Wrangler on a computer:
   `npm install --global wrangler`
3. From this directory, authenticate:
   `wrangler login`
4. Add the TMDB token as a Worker secret (paste it only into the terminal prompt):
   `wrangler secret put TMDB_READ_ACCESS_TOKEN`
5. Deploy:
   `wrangler deploy`
6. Copy the resulting Worker URL, normally `https://einthusantv-live-artwork.<your-subdomain>.workers.dev`.
7. In the GitHub repository, open **Settings → Secrets and variables → Actions → Variables** and create a repository variable named `ARTWORK_SERVICE_BASE_URL` with that Worker URL (no trailing slash). This lets the next Android build point at the live service.

Check that the service is live:
`curl https://YOUR-WORKER-URL/health`

Expected response:
`{"ok":true,"service":"einthusantv-live-artwork"}`

## API

POST `/v1/artwork/batch` with JSON:
```json
{
  "items": [
    { "id": "catalogue-id-1", "title": "Movie title", "year": "2026", "language": "Tamil" }
  ]
}
```

The response contains a `results` array with the same IDs and nullable `posterUrl` / `backgroundUrl` fields. Send no more than 40 items per request.

The Worker searches TMDB using the language locale first and falls back to English if no result is found. Positive and negative results are cached for 24 hours. It deliberately does not proxy image bytes: the app loads TMDB image URLs directly through Coil.

## Security and operations

- Never commit the TMDB token or paste it into source code, Android resources, or a public issue.
- The endpoint is public so TV clients can call it. The TMDB token remains private, but the endpoint should be monitored for unexpected usage. Configure a Cloudflare rate-limiting rule for `/v1/artwork/batch` (for example, 20 requests per minute per IP) before public production use.
- Review TMDB's current attribution and usage requirements and include the required TMDB attribution in the app before public distribution.
- This Worker is separate from the existing Einthusan catalogue service.
