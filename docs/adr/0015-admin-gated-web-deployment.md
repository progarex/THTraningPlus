# ADR 0015: gated React admin deployment

Status: accepted by the user's explicit implementation/deployment request and
subsequent selection of a setup-gated deployment.

## Decision

Implement the new React/TypeScript admin in `apps/admin-web`, preserving the
existing Flutter admin and native Android application. Deploy it to the existing
Free Static Web App, without provisioning a second host or changing SQL billing.

The user confirmed that sign-in should stay gated until External ID/API are
configured. Build the actual typed management client and forms, not a mock admin
presenting sample records as real. Without complete public customer-tenant
configuration, MSAL is not initialized, private requests do not run, sign-in is
disabled and mutation screens are gated. A connection check explicitly verifies
the JSON `/meta` shape and enabled club feature; hosting HTTP 200 is insufficient.

This is a bounded user-approved exception to the original phase order. It is
not P1 closure, an identity registration, API deployment or a real integration
acceptance. The backend contract remains the authority; no new API or auth
semantics were invented to make a demo appear connected.

## Implementation

- React, Vite, MSAL React, TanStack Query and generated OpenAPI types.
- Official supplied brand/font assets, EN/ES and persistent light/dark.
- Account-isolated query clients, in-memory tokens, no automatic mutation retry,
  precise idempotency/ETag headers and explicit API errors.
- Confirmation for access/publication/removal changes; failure retains input.
- Canonical workout library and standalone generated schema validator: no
  runtime schema compilation or relaxed unsafe-eval CSP.
- Static Web Apps CLI deployment to the existing production slot; ephemeral
  process-only deployment token, never echoed or persisted by the script.
- Restrictive deployed CSP, HSTS, nosniff, referrer/permissions policies;
  actual live HTML/bundle SHA256 comparison after publish.

## Limitations

Private workflows are tested with synthetic component/client responses, not
real customer identity or backend/SQL. Live login and management remain blocked.
Logo upload UI, week-wide batch tools, richer visual workout authoring,
invite-accept landing and self privacy/user-detail screens are follow-up scope,
not hidden behind claims of a complete online-platform implementation.
Production activation requires fresh real auth/race/revocation/E2E evidence.
