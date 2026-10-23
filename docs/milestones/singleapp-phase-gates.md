# Single-app platform phase gates

Producer: Lead Architect / Orchestrator.
Date: 2026-10-23.

The latest Build & Deploy specification and ADR 0019 supersede the previous
phase numbering and resource inventory. The owner reports previous Azure
resources deleted. No historical inventory is asserted as current, and no
action outside `rg-opentrainingplus` is authorized.

## P0 — design reconciled for the authentication slice

- [Accepted architecture](../adr/0019-web-sessions-and-android-app-keys.md).
- [Superseding API agreement](../migration/singleapp-contract.md).
- [QA plan updated before implementation](../../tests/singleapp/test-plan.md).
- [Lead authorization and producer ownership](../handoffs/platform-20261023-p0.md).
- [Current free-tier research](../finops/cost-model.md).

The human approved app-key/refresh-token renewal without an access JWT and
lazy non-status cache refresh to avoid a ten-minute SQL keep-alive timer.
Existing code/library/branding are reused; no second SPA/server is introduced.
Generated OpenAPI and full endpoint/data parity are implementation acceptance
outputs, not proof supplied by the design documents.

## P1 — local implementation authorized; full acceptance pending

Implement the split web/app authentication, update the SPA and prepare owner-run
bootstrap. Run local type/build/unit/component/HTTP checks. Preserve unrelated
dirty work and Android offline data/behavior.

The previous owner declined local SQL installation. Do not install Docker or
SQL implicitly, use a mock as SQL acceptance, or access a former Azure database.
Real SQL migration, constraints, races and least-privilege identity checks must
execute in an approved local/container/CI environment before P1 closes.
Full target feature and route parity also remain prerequisites.

## P2 — provisioning/deployment blocked

The owner must run `infra/bootstrap.sh` using their own sign-in and supply
the RG-only federated deployment identity. Validate regional free-tier
availability, budget/currency and actual SQL hard-stop settings. P1 must pass
before provisioning and deploying the replacement. Bicep or a build artifact
alone does not establish that anything was deployed.

## P3 — Android cutover not started

After P2, generate the native client from the new executable API contract,
inject per-flavour app keys through excluded local/CI configuration, preserve
Keystore/offline data and validate status, membership/WOD sync and local library
import. Never commit an app key or repoint Android to an unverified service.

## P4 — verification not started

Execute the complete endpoint x role x client authorization matrix and deployed
browser/device E2E; pass Android offline regression. Observe actual Azure cost
and F1/SQL quotas for 48 hours. SQL must remain paused during status polling.
Independent security review, dependency checks and no open P0/P1 defects are
required. Scoped design review is not full release sign-off.

## P5 — handover not started

Complete the [runbook](../runbook.md), credentials handover, tested backup/restore
and actual QA/Security sign-offs. No default credentials, invented cost report,
instant 48-hour observation or completion claim is permitted.
