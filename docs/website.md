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
└── {en,es,ca,it,fr}/
    ├── index.html      app introduction and features
    └── privacy.html    privacy policy
```

## Keeping content in sync

- `en/privacy.html` and `es/privacy.html` must match the in-app policy in `apps/android/feature/workouts/.../PrivacyPolicy.kt` word for word. `PrivacyPolicyDocumentTest` fails if they drift. Change the Kotlin file and both pages together, and update the "Last updated" date.
- `ca`, `it` and `fr` are translations. They say that the English version prevails, so update them whenever the English text changes.
- The feature list mirrors the in-app Help (`HelpContent.kt`). Update all five landing pages when a feature changes.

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

Use the English policy page as the privacy policy URL (Policy › App content › Privacy policy, and the store listing), for example:

```
https://opentrainingplus.pages.dev/en/privacy.html
```

The landing page (`https://opentrainingplus.pages.dev/`) can be used as the store listing **Website**.
