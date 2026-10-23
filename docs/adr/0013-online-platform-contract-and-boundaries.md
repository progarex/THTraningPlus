# ADR 0013: additive online clubs platform and v1 contract

Role: Tech Lead / Orchestrator.
Status: proposed until the P0 checklist and contract validation pass.

## Context

The online-platform specification adds clubs and WOD management. It does not
authorize replacing the native Android application, uploading personal training
history, resetting Room, or deploying billable resources without approval.
The old Flutter/Supabase examples are not the new runtime.

## Decision

- `contracts/openapi.yaml` is the sole clubs API contract. Lead owns edits.
  `contracts/workout.schema.json` defines the existing Android workout wire shape;
  the sync script derives its OpenAPI models, rather than inventing a web format.
- Preserve `apps/android`; the specification's `/android` means that existing
  application, not a second app or a disruptive directory move.
- New React/TypeScript/Vite admin belongs in `apps/admin-web`, separate from the
  historical Flutter admin. New .NET isolated Functions belong in `backend/azure`.
  These paths are reserved; their applications are not implemented by this ADR.
- Adopt Functions 4/.NET 10 LTS; Flex on-demand/zero always-ready is the proposed
  hosting default. SQL free-offer serverless, SWA Free and private LRS blobs are
  conditional on the actual subscription/region. See the cloud handoff.
- Separate the workforce/resource tenant from the External ID customer tenant.
  Supported MSAL PKCE clients obtain delegated API access tokens. Validate the
  configured issuer, tenant, audience, scope, signature and token lifetime.
  Every protected request then checks current SQL user status and relationships.
- Authorization precedes private cache hits, 304s and idempotent replays.
  Therefore **private 304 does not mean SQL-free**. Security wins over the
  specification's incompatible aspiration to avoid SQL on most private syncs.
  SQL-free `/meta` and short-lived public caches remain legitimate savings.
- No polling SQL health checks, scheduled publication sweeper or startup migration.
  Scheduled WODs become visible when `publishAt <= server UTC now`; public/member
  reads evaluate this condition and cached responses expire at the next boundary.
  Privileged reads retain the stored SCHEDULED status.
- Add missing design-completion operations: export self, accept owner invite,
  request logo upload, list/revoke owner invites, self privacy status and retrieve
  administrator user detail.
  These are required by the stated UX/security lifecycle, not extra products.
- An invite is queued, not "sent", until delivery is actually confirmed.
  A trusted verified-email assurance policy is required for direct email grants
  and acceptance. A signed but unverified email claim is insufficient.
- Deletion is asynchronous: immediately deny normal access, then erase online
  data/deprovision identity using a durable job. Export/deletion status remain
  available to the same validated identity even if administratively disabled.
  A restricted subject-digest suppression record prevents accidental JIT
  resurrection; privacy approval must define its legal basis and retention.
- Freeze contract v1 only after design validation. Breaking changes require a
  subsequent ADR/version; additive changes require ADR amendment plus regenerated
  types and updated test matrix.

## Phase gates

P0 closes only with contract/schema validation, model, ADR, threat model and
test plan. P1 then creates IaC/schema/auth/CI foundations. P2 needs an explicitly
closed P1; P3 needs actual dev identity/resources and P2 completion. P4 requires
real integration, security and measured cost evidence. Stubs and mocks do not
close runtime, authorization, deployment or E2E gates.

## Consequences

The local training experience remains independent of Azure availability.
Fresh authorization, SQL wake costs, privacy suppression retention and verified
email assurance are explicit constraints, not hidden optimistic assumptions.
Cloud deployment is blocked until the inputs/approvals in `open-questions.md`.
No Azure account, tenant, billing eligibility or runtime security is verified
by this design decision.
