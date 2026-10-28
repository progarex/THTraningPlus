# Prompt: recreate the OpenTraining+ static website

This is a self-contained implementation brief, not an instruction to deploy
or change the current live site. Use authorized original branding/screenshots
from this repository. Exact source can be recovered from Git baseline `5d26a7e`.

---

Build a lightweight public marketing/privacy website for **OpenTraining+**,
the native Android training journal described in [the app guide](../APP-GUIDE.md).
This is NOT the old club administration SPA: no React runtime, account system,
API/backend, database, analytics, advertising, cookies or external scripts.
Use static HTML, CSS and one small local language-selection script.

## Structure and navigation

```text
apps/site/
  index.html
  404.html
  robots.txt
  _headers
  _redirects
  assets/
    style.css
    lang.js
    icon-512.png
    og-image.png
    screens/en/
    screens/es/
  en/index.html, en/privacy.html
  es/index.html, es/privacy.html
  ca/index.html, ca/privacy.html
  it/index.html, it/privacy.html
  fr/index.html, fr/privacy.html
```

Support English, Spanish, Catalan, Italian and French, explicit language links
on every page, proper `lang`/`hreflang`, selected language and skip-to-content.
The root script inspects preferred browser languages, strips region subtags,
selects the first supported language and otherwise uses English.
Keep root-relative local links and a working no-JavaScript language chooser.

## Branding and responsive presentation

Reuse original icon/logo, orange/ink visual identity, typography and local
screenshots. Include semantic header/navigation, hero, feature cards, screen
gallery, developer-support section, FAQs, privacy/contact footer and useful 404.
Create compact mobile and wide desktop layouts with no horizontal scrolling.
EN/CA/IT/FR may use the English screenshot set; ES uses Spanish.
Site screenshots are local downscaled assets, not remote third-party images.

Include page titles, descriptions, viewport/theme metadata, favicon, social
preview metadata, alternate languages and search-engine discovery. The Android
app supports four languages, not French; do not claim full four-language UI
coverage before it has actually been completed.

## Features to describe accurately

- Free local training log, library/search/filter, custom multi-block workouts,
  typed results, history/calendar/PRs, programs and local profile.
- Running/cycling/walking/hiking/trail GPS with active-session notification,
  recorded metrics, route, optional map tiles and privacy trimming.
- Offline workout OCR, gym timers, competition recording, educational muscle
  maps, labelled calorie estimates, appearance options and kg/lb.
- User-controlled JSON/file sharing and AI-prompt workflow, not embedded AI.
- Optional Google Play tips that unlock nothing.
- A feature card with stable anchor **`health-connect`**, plus a wearable FAQ:
  completed source activity imports, positive-distance runs/trails -> Free run,
  walks -> Walk, other activities retain names, foreground/header refresh,
  source attribution and average/maximum HR, active kcal, steps when provided.
- Health Connect supports **summary images AND videos** with available metrics
  and attribution; preview before save/share, nothing sent automatically.
  Health data stays out of data exports and AI prompts.
- Garmin support is conditional on Garmin Connect writing compatible records.
  No Garmin login/cloud API is connected to OpenTraining+. Source apps may use
  their own clouds. Android 8+ app support is separate from Health Connect's
  Android 9+/provider requirement and camera recording's Android 10+ requirement.

Never advertise removed club services, automatic cloud syncing, direct watch
pairing or guaranteed fine-grained split data.

## Privacy policies and legal accuracy

Each locale has a complete readable policy with support contact
**OpenTraining+ Support, opentrainingplus@gmail.com**.
Use current in-app policy sections as canonical for EN/ES/CA/IT and translate
consistently for French. In-app/public paragraphs must match exactly where
tested; never replace the policy with a vague local-only slogan.

Cover local storage/profile/history/routes/media, Android backup exclusion,
Health Connect read permissions/foreground refresh/source attribution/deletion,
provider-cloud caveats, optional location, Google Play services, camera/audio,
OpenStreetMap IP/tile-area exposure, explicit image/video/file sharing, no
embedded AI, optional tips, children, deletion/contact and policy date.

User-initiated health image/video sharing is an explicit exception to remaining
health data local: nothing is sent automatically, no server upload/export/AI
inclusion, and receiving-app policies apply after sharing. Do not claim health
data can never appear in any image/video.

Distinguish website hosting: Cloudflare may process technical IP/request data to
serve/protect the site even though no analytics/cookies/scripts are installed.
Keep OpenStreetMap attribution and trademark/non-affiliation notices as needed.

## Hosting and security

Keep the root `wrangler.jsonc` configured as Worker **opentrainingplus**,
compatibility date `2026-09-01`, asset directory `./apps/site`,
`not_found_handling: "404-page"`, `html_handling: "auto-trailing-slash"`.
There is no website compilation step and no need for a website GitHub workflow.
Cloudflare Git integration or an explicit authorized `npx wrangler deploy`
publishes only static site assets. Never deploy the whole repository or keys.

The known origin is
`https://opentrainingplus.opentrainingplus.workers.dev/`;
the English policy resolves at `/en/privacy` (HTML-extension redirects apply).
Add aliases `/privacy`, `/privacy-policy`, `/privacidad` to their policy pages.

Use local-only sources with CSP:

```text
default-src 'none'; style-src 'self' 'unsafe-inline'; script-src 'self'; img-src 'self'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'
```

Also send `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer`,
`X-Frame-Options: DENY` and a restrictive Permissions-Policy disabling camera,
microphone/geolocation/cohort features. Cache `/assets/*` for one day and bump
the stylesheet query-version when changing CSS.

## Acceptance

Validate all five landing pages at 390px and 1280px, every policy, locale/contact
links, local assets, anchor navigation, no overflow and meaningful alt text.
Check app/public policy parity, no external scripts/styles, correct security
headers and actual live HTTP content after an explicitly authorized deployment.
Do not equate local source changes with a successful deploy.
