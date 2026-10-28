# OpenTraining+ website

Static site in English, Spanish, Catalan, Italian and French, with a landing page and a privacy policy per language. It has no build step, cookies, analytics or third-party requests.

```
apps/site/
├── index.html          language chooser; assets/lang.js redirects to the browser language
├── 404.html
├── _headers            Cloudflare security headers (strict CSP)
├── _redirects          /privacy → /en/privacy.html, /privacidad → /es/privacy.html
├── robots.txt
├── assets/             style.css, lang.js, icon-512.png, og-image.png
│   └── screens/{en,es}/  540×960 JPEG copies of the store screenshots
└── {en,es,ca,it,fr}/
    ├── index.html      app introduction and features
    └── privacy.html    privacy policy
```

## Keeping content in sync

- `en/privacy.html` and `es/privacy.html` must match the in-app policy in `apps/android/feature/workouts/.../PrivacyPolicy.kt` word for word. `PrivacyPolicyDocumentTest` fails if they drift. Change the Kotlin file and both pages together, and update the "Last updated" date.
- `ca`, `it` and `fr` are translations. They say that the English version prevails, so update them whenever the English text changes.
- Every policy explains that health data stays local unless the user explicitly saves or shares a reviewed summary image or video with source attribution. Nothing is sent automatically. Health data remains excluded from data exports and AI prompts.
- The feature list mirrors the in-app Help (`HelpContent.kt`). Update all five landing pages when a feature changes.
- The "screens" gallery on each landing page uses `assets/screens/es` for `es` and `assets/screens/en` for `en`, `ca`, `it` and `fr`. Images must stay under `assets/` because the CSP only allows `img-src 'self'`.
- `/assets/*` is cached for a day. After changing `style.css`, bump the `?v=` number on its `<link>` in every HTML page so returning visitors get the new file.

## Screenshots

The full-size Play Store screenshots are in `assets/store/screenshots/{en,es}/`: eight 1080×1920 PNGs per language, numbered in listing order. Upload them under Grow › Store presence › Main store listing › Phone screenshots, with the `es` set in the Spanish translation of the listing. The site copies are the same images downscaled.

To recreate them with the same demo data:

1. Start an emulator, uninstall any release build, and install the debug app and its test APK: `gradlew :app:installDebug :app:installDebugAndroidTest`.
2. Seed the demo profile, results and a GPS run. **This replaces the app's database.** Use `storeLang es` for Spanish:
   ```
   adb shell am instrument -w -e class dev.trainingplus.StoreScreenshotSeed -e storeSeed true -e storeLang en dev.trainingplus.journal.test/androidx.test.runner.AndroidJUnitRunner
   ```
3. Set a 9:16 screen and a clean status bar: `adb shell wm size 1080x1920`, then enable System UI demo mode (`am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930`).
4. In the app, start the "Improve your HYROX time" program from the previous Monday, and turn on the OpenStreetMap basemap and pace colouring on the run's activity summary.
5. Capture with `adb shell screencap -p`. Afterwards, run `adb shell wm size reset` and exit demo mode.

The seeder (`apps/android/app/src/androidTest/.../StoreScreenshotSeed.kt`) is skipped in normal test runs unless `storeSeed` is `true`.

## Preview locally

Any static server works, for example `npx serve apps/site`. Opening the files directly from disk won't work because the links are root-relative (`/en/`).

## Deploy to Cloudflare Pages

Option A, dashboard upload (no Git needed):

1. Cloudflare dashboard › Workers & Pages › Create › Pages › **Upload assets**.
2. Name the project (for example `opentrainingplus`). The site will be at `https://opentrainingplus.pages.dev`.
3. Upload the contents of `apps/site` (the folder itself, not a zip of the repo).

Option B, Wrangler CLI:

```
npx wrangler pages deploy apps/site --project-name opentrainingplus
```

Option C, Git integration (current setup: project `opentrainingplus` connected to `progarex/THTraningPlus`, production branch `main`). Every push to `main` redeploys.

- **Workers project** (Cloudflare's default for new Git imports): the root [`wrangler.jsonc`](../wrangler.jsonc) publishes `apps/site` as static assets. Settings › Build: root directory `/`, build command empty, deploy command `npx wrangler deploy`. URL: `https://opentrainingplus.<account>.workers.dev`.
- **Pages project**: Settings › Builds & deployments: framework preset **None**, build command empty, build output directory `apps/site`, root directory empty. URL: `https://opentrainingplus.pages.dev`. Pages ignores `wrangler.jsonc`.

Optional: add a custom domain under the project's **Custom domains** tab.

## Play Console

Live site: <https://opentrainingplus.opentrainingplus.workers.dev/> (Workers project `opentrainingplus`, deployed on every push to `main`). Cloudflare drops the `.html` extension with a redirect, so `/en/privacy.html` is served at `/en/privacy`.

Use the English policy page as the privacy policy URL (Policy › App content › Privacy policy, and the store listing):

```
https://opentrainingplus.opentrainingplus.workers.dev/en/privacy
```

The landing page (`https://opentrainingplus.opentrainingplus.workers.dev/`) can be used as the store listing **Website**.
