# EinthusanTV live artwork API (Render)

This small Node.js web service looks up missing movie artwork through TMDB. The TMDB Read Access Token is stored as a Render environment secret and is never included in the Android app.

## Deploy on Render

1. In Render, choose **New → Blueprint** and connect the `Vijaye82/EinthusanTV` GitHub repository.
2. Select the `feature/live-artwork-service` branch when prompted. The Blueprint file is at the repository root (`render.yaml`).
3. Render will detect the Blueprint and show the `einthusantv-live-artwork` web service. When prompted for `TMDB_READ_ACCESS_TOKEN`, enter your TMDB API Read Access Token as the secret value, then choose **Apply**. If Render does not prompt for it, add it later under the service's **Environment** tab and save changes.
4. Wait for the first deployment to finish. In the service's **Settings**, confirm the generated public URL, for example `https://einthusantv-live-artwork.onrender.com`.
6. Open `https://YOUR-SERVICE-URL/health`. Expected response:
   `{"ok":true,"service":"einthusantv-live-artwork"}`

The API route is `GET /v1/artwork?id=...&title=...&year=...&language=...`. It returns the catalogue ID and nullable `posterUrl` / `backgroundUrl` fields. It searches TMDB using the movie-language locale first and falls back to English if there are no results. Results are cached in memory for 24 hours, and identical simultaneous lookups are coalesced.

## Connect the Android build to the service

After the service is live, open GitHub → **Settings → Secrets and variables → Actions → Variables** and add/update:

- `ARTWORK_SERVICE_BASE_URL` = the Render service URL, with no trailing slash (for example `https://einthusantv-live-artwork.onrender.com`).

The existing Android workflow already passes this variable into the APK build. The app's catalogue client already calls `/v1/artwork`; no Android source change or APK build is needed just to deploy the backend. A later APK build will embed the URL.

## Free-plan note

Render free web services can spin down after 15 minutes without inbound traffic. The first request after spin-down may take about a minute while the service starts. Free instances also have ephemeral local storage, so this API deliberately keeps its cache in memory and can rebuild it after a restart. Paid always-on hosting avoids the cold-start behaviour.

## Security and usage

- Never commit the TMDB token or add it to Android app configuration.
- The public endpoint applies a basic per-IP request limit; it is not a substitute for production abuse monitoring.
- Review TMDB's current attribution and usage requirements and include the required TMDB attribution in the app before public distribution.
- This artwork API is separate from the existing Einthusan catalogue service.
