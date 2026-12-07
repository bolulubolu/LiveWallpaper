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

## v2.1
- Default language Traditional Chinese (HK); EN / 中 button in the top bar switches language
- New elements: meteors, butterflies
- Advanced mode: per-element amount, speed, colour and opacity (tap an element chip to edit it)
- Advanced mode keeps a mini live preview + "Set as wallpaper" pinned at the top
- Auto-rotate options now in a 2x2 grid (no more cut-off buttons)

## v2.2
- Power saving no longer switches effects off: it only lowers the frame rate and halves the element count
  (the Power card shows "now: power saving ON/normal"). Preview now follows the same rule as the wallpaper.
- Moving backgrounds (even numbers, left column, marked ▶) are much more visible; fireworks and meteors are bigger and brighter.
- Nature backgrounds #9 and #10 are now Sunset (日落) and Afterglow (晚霞).
- Optional open-source sprites for petals / leaves / snow / trees: see app/src/main/assets/sprites/README.txt and CREDITS.md

## v2.3
- Removed the drifting-cloud effect
- Glow opacity 20%, wave opacity 15%
- Elements inside Romantic hearts, Dreamy bokeh, Four seasons, Watercolour, Abstract, Flowers and Storybook (clouds) backgrounds
  now drift slowly and slightly (separate element layer); ▶ marks every background that moves

## v2.4
- App icon added: adaptive icon (purple-pink gradient, white heart + sparkles), themed (monochrome) icon for Android 13+, PNG fallbacks for Android 7.x.
