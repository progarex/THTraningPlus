# OpenTraining+ Admin web deployment

Verified: 2026-10-22. Release: **0.1.0**.

**Live:** https://victorious-sky-0879fb503.3.azurestaticapps.net/

The branded React admin now replaces Azure's default landing page on the
existing Free Static Web App in `rg-opentrainingplus-dev`. No extra Azure
resources or paid hosting tier were created for this release.

## Delivered

- Responsive OpenTraining+ navigation/overview using official logos/fonts.
- EN/ES and persistent light/dark theme.
- Explicit setup/connection state with sign-in disabled until identity exists.
- MSAL PKCE integration with public build-time customer tenant configuration.
- Contract-typed clubs create/edit/archive, owner invitation/revocation,
  membership approval/rejection/removal, WOD authoring/publication/duplication,
  platform-user access administration and filtered audit views.
- Canonical 135-workout library and schema-validated prescription editor.
- Loading/error/empty states, pagination, concurrency/idempotency headers,
  confirmations and retained form input after failure.
- Reproducible build, deployment and byte-level live verification scripts.

## Verification

- TypeScript strict check and production Vite build: PASS.
- **26 tests / 4 files: PASS**. Tests cover fail-closed identity config, gated
  navigation, language/theme persistence, network/problem responses, authorization
  headers, idempotency, ETags, confirmations, retained failed forms, library schema,
  malformed prescription rejection and club-local dates/DST.
- Production dependency advisory check: **0 vulnerabilities** at verification.
  This excludes development/deployment tools and is not a penetration test.
- Local and live browser: real page renders, supplied images load, no initial
  page errors/CSP errors; sign-in remains disabled.
- Responsive layout: no horizontal document overflow at 1440, 768, 390, 320 px.
- Browser interaction: mobile navigation, EN/ES and theme persistence checked.
- Live response headers: strict CSP without unsafe-eval/unsafe-inline, framing
  denied, nosniff, no-referrer and HSTS.
- Live release marker, JavaScript and CSS SHA256 equal the local production build.

Build marker: `/release.json`. Source: [admin app](../../apps/admin-web/README.md).
Decision: [ADR 0015](../adr/0015-admin-gated-web-deployment.md).

## Honest activation boundary

The user explicitly selected deployment with sign-in gated until identity/API
configuration. No customer tenant/client registration was supplied or created.
The standalone Functions host still has no clubs API implementation. Therefore
**no private club data or actual admin writes are live**; visible setup state is
intentional. Synthetic tests are not SQL, Entra or online E2E acceptance.

Activate only after deploying the backend and configuring the External ID SPA
client, authority and delegated API scope, followed by rebuild/deploy and real
role-matrix testing. Static SWA app settings cannot retroactively change a Vite
bundle. Follow-up client scope (logo upload, batch-week tools, visual builder,
invite acceptance and privacy/detail pages) is listed in the app README.
The Android app remains local/offline; it is not connected by deploying this SPA.
