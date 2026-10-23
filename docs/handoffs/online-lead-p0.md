# Online Lead handoff — design and authorized cloud exception

Role: Tech Lead / Orchestrator. Status: **P0 contract candidate validated,
not yet frozen; P1 partially provisioned by subsequent explicit user request.**

## Persisted design artifacts

- Authoritative `contracts/openapi.yaml`: 38 candidate operations.
- Canonical workout JSON Schema and reproducible OpenAPI schema synchronization.
- `contracts/generated/club-api.d.ts`: actual generated type declarations.
- Relational/transaction model in `contracts/data-model.md`.
- ADR 0013, architecture, threat model, QA plan, cost model, runbook and open gates.
- Cloud/QA engineer handoffs; independent security design review incorporated.

## Evidence

Node 24.22.1 portable official archive verified against its published SHA256.
Pinned contract dependencies/lockfile restored. Canonical schema accepted all
135 authorized workout fixtures and rejected extra properties/empty blocks.
38 operation IDs/references/authorization labels/concurrency conventions passed.
Derived workout models match the canonical schema. OpenAPI lint passed with
documentation warnings; TypeScript declarations generated successfully.
These checks are structural, not SQL/domain/auth/Android execution evidence.

## User-authorized infrastructure work

The user interrupted P0 to explicitly request the lowest-cost usable Azure
foundation and a new resource group exclusively for this app. CLI sign-in and
subscription/region choices were confirmed through structured prompts.
The bounded infrastructure exception is recorded in ADR 0014 and the
verified development deployment record. It does **not** close P1 or authorize
P2 application implementation against incomplete auth/schema foundations.

Actual provider behavior supersedes the initial research assumption:
West Europe SQL was restricted; the user approved North Europe SQL.
Free-offer AutoPause rejected 15 idle minutes and required 60.
SQL hard stop, USD 10 notifications, SQL 70%-compute alert, keyless private
storage, no always-ready and scoped runtime SQL grants are actually deployed.
Twenty live infrastructure assertions plus SQL identity/permission checks passed.

## Decisions for QA reconciliation before freeze

The original 31-row test plan predates the contract. Expand it to all 38
operations, including owner invite accept/list/revoke, admin user detail, logo
upload, self export and self privacy status. Apply ADR 0013/data-model semantics:

- 404 for inaccessible/unlisted resources, archived read-only owner management,
  published-only member reads, current SQL authorization before private 304.
- Disabled users cannot use normal protected routes, but same-subject privacy
  rights do not depend on ACTIVE; deletion is 202 plus durable status.
- Exact username algorithm, two active unique indexes, rolling limits/cooldown,
  first-ever approval/favourite behavior and explicit-null semantics.
- Required If-Match, 24-hour scoped receipts, expiring authenticated cursors,
  account-scoped atomic delta/tombstones and no implicit result upload.
- UTC scheduling, club-local today/DST and immutable imported WOD provenance.
- Verified-email assurance/provider absence blocks grant/delivery explicitly.

## Remaining gates

P0: QA reconciliation, final Kotlin/domain invariant parity cases and Lead freeze.
P1: full application migration/schema, separate federated migration/CI identity,
External ID customer registrations/verified-address policy and auth foundations.
P2/P3/P4: applications, real dev integration, seed/auth/race/E2E/device/cost/privacy
and security acceptance. None are implied by default hosting HTTP 200.
The original offline Android worktree remains intact; no commit/push was made.
