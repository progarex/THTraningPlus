# OpenTraining+ Admin

React/TypeScript/Vite SPA, deployed to the existing Azure Static Web App. This
replaces Azure's landing page, not the historical Flutter admin. It introduces
no Android data migration or personal-training upload.

## Run / verify

Node 24 LTS:

```powershell
npm ci
npm test
npm run build
npm run dev
```

`npm run preview` serves the production bundle locally. Brand files are copied
from the authorized repository assets; fonts ship with their OFL notices.
The workout validator is generated from the canonical JSON Schema at build/test
time. Runtime uses standalone code, not Ajv dynamic compilation, so production
CSP needs neither unsafe-eval nor unsafe-inline.

The generated OpenAPI declarations in `contracts/generated/club-api.d.ts` drive
the typed client. Regenerate them through the contracts package when the Lead
changes the contract. Tests use synthetic responses and are not real SQL/auth
acceptance evidence.

## Configuration

Copy `.env.example` to `.env.local` only to override the public API URL. Accounts
now use database-backed usernames and salted password hashes (ADR 0016), with no
External ID tenant. Never add passwords or secrets to Vite build variables.
Legacy External ID variables are rejected rather than silently substituted.
The API base defaults to the deployed Functions host's `/api/v1`.
The public **Club directory** remains accessible without an account: it requests
the live API's listed club search, pagination and details without an Authorization
header. Failed requests display an explicit error, never synthetic club records.
The Connection page calls only SQL-free `/meta` on explicit request and checks
for JSON with clubs enabled; an Azure welcome page is not a healthy API.

For activation, apply the three API SQL migrations and configure
`AuthenticationMode=password`, `CLUBS_API_ENABLED=true`, runtime managed-identity
SQL and a stable cursor signing key. New registrations have no administrative
rights. A privileged operator must explicitly bootstrap the first registered
user by immutable UserId with the audited SQL operation; no public bootstrap,
default password or first-user administrator exists.

Sign in / Create account use the real API. Password fields clear on submission.
Opaque one-hour bearer sessions stay only in memory, never local/session storage.
Logout revokes the SQL session; a failed revocation is explicit, while local
credentials are still cleared. Reload requires another sign-in. Password recovery
and verified-email invitation delivery remain follow-up work.

Query clients are isolated by account/session and cleared/cancelled on account
changes and expiry. Navigation reflects DB `/me`
roles, but it is never server authorization. API errors remain explicit; no
private data falls back to mock records. Mutations are not automatically retried,
use contract idempotency/precondition headers, and invalidate authorized queries
only after success. A stale version requires refresh/review.
Creation/duplication forms retain their receipt key for unchanged input after a
failed response, so a manual retry cannot silently create a second record.
Changed input gets a new key; successful completion clears that logical action.

## Implemented management surfaces

- Clubs: paginated search, create/edit, archive/reactivate, club selection.
- Owners: paginated ownership/invite status, invite/grant, revoke owner/invite;
  queued delivery is never labeled as confirmed sent.
- Members: pending requests, approval/rejection with reason and roster removal;
  owner contacts use masked fields only.
- Programming: club-local date range, draft/scheduled/published workflows,
  original generated workout library and schema-validated prescription editor,
  edit/publish/unpublish/delete/duplicate.
- Users: paginated search, enable/disable and admin grants/revocation.
- Audit: paginated club/date filters and safe event projections.
- Responsive navigation, keyboard-accessible native dialogs, EN/ES, saved
  light/dark preference, setup/connection and explicit loading/error/empty states.

These workflows are client implementations; production authorization is enforced
by the API, not by the visible buttons. Full role/race/revocation acceptance,
logo upload UI, week-wide batch tooling, invitation-accept landing, richer
visual prescription authoring and user detail/export/erasure UI remain follow-up
work rather than implied shipped backend capabilities.

## Publish

Use the repository's `infra/azure/Deploy-Admin.ps1` with an explicit subscription.
It checks the existing app's ownership/Free tier, builds, then uses the official
SWA CLI. The deployment token is held only in a temporary process environment
variable and restored/cleared in `finally`; never printed or written to source.
Production CSP/headers and the exact deployed asset hashes must be checked after
publishing. Azure CDN propagation can briefly return old HTML or asset 404s;
recheck the live verifier after propagation rather than declaring that a
successful upload is acceptance. HTML revalidates and hashed assets are immutable.
`release.json` identifies the actual static build.
