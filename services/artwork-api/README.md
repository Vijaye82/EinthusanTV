# EinthusanTV live artwork API (Render)

This small Node.js web service looks up missing movie artwork through TMDB. The TMDB Read Access Token is stored as a Render environment secret and is never included in the Android app.

## Deploy on Render

1. In Render, choose **New → Blueprint** and connect the `Vijaye82/EinthusanTV` GitHub repository.
2. Select the `feature/live-artwork-service` branch when prompted. The Blueprint file is at the repository root (`render.yaml`).
3. Render will detect the Blueprint and show the `einthusantv-live-artwork` web service. When prompted for `TMDB_READ_ACCESS_TOKEN`, enter your TMDB API Read Access Token as the secret value, then choose **Apply**. If Render does not prompt for it, add it later under the service's **Environment** tab and save changes.
4. Wait for the first deployment to finish. In the service's **Settings**, confirm the generated public URL, for example `https://einthusantv-live-artwork.onrender.com`.
6. Open `https://YOUR-SERVICE-URL/health`. Expected response:
   `{"ok":true,"service":"einthusantv-live-artwork"}`

The API route is `GET /v1/artwork?id=...&title=...&year=...&language=...`. It returns the catalogue ID and nullable `posterUrl` / `backgroundUrl` fields. It searches TMDB using both the movie-language locale and English, then ranks candidates using accent-insensitive title similarity and release year. Successful matches are cached in memory for 24 hours; misses are not cached, and identical simultaneous lookups are coalesced.

OpenSubtitles.com proxy routes are also available. `GET /v1/subtitles/search?title=...&year=...&language=Tamil&imdb_id=...` searches the official OpenSubtitles REST API v1 and returns a capped, display-safe list of subtitle releases and file IDs. `POST /v1/subtitles/download` accepts JSON `{"fileId":12345}`, requests a temporary download URL from OpenSubtitles, validates the returned host, downloads the subtitle (maximum 5 MB), and returns its UTF-8/base64 content for the Android client. When no IMDb ID is supplied, the proxy optionally resolves one through TMDB only if the normalized movie title and release year both match exactly and the match is unambiguous; otherwise it falls back to the title/year query. Resolved IDs are cached briefly. The API key is read only from the Render `OPENSUBTITLES_API_KEY` environment secret; it is never returned to the client. The proxy requires a title and language, applies the service per-IP rate limit, does not cache download links, and does not require OpenSubtitles account credentials for the anonymous API allowance. The Android Player Lab already provides the client-side language selection, search, release selection, download and SRT/VTT ExoPlayer loading UI. Live endpoint and physical-device end-to-end verification are still required.

A separate read-only credits route is available at `GET /v1/credits?title=...&year=...&language=Tamil`. It uses the same strict title/year/original-language matching policy, but does not require a movie poster or backdrop to exist. On a confident match it fetches TMDB's movie credits and returns the TMDB movie ID plus Music-department composer/music-director credits, including each person's TMDB ID. Confident matches are cached in memory for 24 hours; no-match responses are not cached. This endpoint is additive and does not change either existing route. It shares the service's per-IP request limit.

## Connect the Android build to the service

The Android app's Gradle configuration now defaults `ARTWORK_SERVICE_BASE_URL` to `https://einthusantv-live-artwork.onrender.com`. You can override it for another environment with the Gradle property `-PartworkServiceBaseUrl=...` or the `ARTWORK_SERVICE_BASE_URL` environment variable. The catalogue client already calls `/v1/artwork` to fill missing poster and backdrop URLs (up to 40 lookups per catalogue refresh, with four requests in flight). The URL is embedded in the app at build time; no TMDB token is included in the APK.

## Free-plan note

Render free web services can spin down after 15 minutes without inbound traffic. The first request after spin-down may take about a minute while the service starts. Free instances also have ephemeral local storage, so this API deliberately keeps its cache in memory and can rebuild it after a restart. Paid always-on hosting avoids the cold-start behaviour.

## Security and usage

- Never commit the TMDB token or OpenSubtitles API key, or add either to Android app configuration. Store both only as Render environment secrets.
- The public endpoint applies a basic per-IP request limit; it is not a substitute for production abuse monitoring.
- Review TMDB's current attribution and usage requirements and include the required TMDB attribution in the app before public distribution.
- This artwork API is separate from the existing Einthusan catalogue service.
