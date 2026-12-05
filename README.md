# 動態桌布 / Live Wallpaper (Android, Kotlin)

- 100 backgrounds (10 styles x 10), 8 animation elements, simple (3-step) + advanced mode
- Power saving (manual / auto by battery), auto background rotation, Home/Lock separate settings
- Traditional Chinese (HK) + English, APK well under 200 MB (about 1-2 MB)

## Build locally
Open in Android Studio (Koala or newer) -> Run.

## Get a shareable download link (no Android Studio needed)
1. Create a GitHub repository and upload this whole folder (keep the `.github` folder).
2. Actions tab -> "Build APK" -> Run workflow. The APK appears as an artifact.
3. For a permanent public link: create a tag, e.g. `git tag v2.0 && git push --tags`.
   Link: https://github.com/<user>/<repo>/releases/latest/download/LiveWallpaper.apk
4. On the phone: open the link, allow "Install unknown apps" for the browser, install.

## Use real images instead of generated art
Put JPGs in `app/src/main/assets/bg/` named `bg_000.jpg` ... `bg_099.jpg` (portrait, ~1080x1920).
Slots without a file keep the generated art. Check each image's licence (CC0 / Pexels / Pixabay / Unsplash).
