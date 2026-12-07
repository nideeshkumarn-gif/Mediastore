# Mediastore

A small Android app (Kotlin, Jetpack Compose, Material 3) with three tabs:

- **Status**: browse WhatsApp / WhatsApp Business statuses you've viewed and save photos or videos to your gallery.
- **Instagram**: paste (or share from Instagram) a public post or reel link and download its photos/videos.
- **Saved**: everything you've saved, with preview, share and delete.

Light and dark themes follow the system. Saved files go to `Pictures/Mediastore` and `Movies/Mediastore`.
Requires Android 10 or newer.

## Build

- **Android Studio**: File > Open this folder, wait for sync, then Run, or Build > Build APK(s).
- **Command line** (Android SDK installed): `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`
- **GitHub**: push to a GitHub repo; the workflow in `.github/workflows/build.yml` builds the APK and attaches it to the run as an artifact.

The release build is signed with the debug key so it installs directly; use your own keystore before publishing to the Play Store.

## Notes

- WhatsApp statuses live in `Android/media/com.whatsapp/WhatsApp/Media/.Statuses`. On first launch the app opens the system folder picker at that folder; tap **Use this folder** then **Allow**.
- Instagram has no public download API. The app looks posts up inside a hidden WebView on instagram.com using the endpoints Instagram's own website uses (logged-in media info API, then the logged-out GraphQL post query, then data embedded in the page). If Instagram refuses logged-out lookups, tap **Log in** on the Instagram tab once; the login happens on Instagram's own page and only its cookies are kept. These endpoints can change at any time (see `LOGGED_OUT_DOC_ID` in `InstagramFetcher.kt`). Downloading other people's content may conflict with Instagram's terms; only save what you have the right to use.
