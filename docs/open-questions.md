# Online platform inputs and open gates

Role: Tech Lead. No secrets belong in this document, source or chat.

## Defaults decided in ADR 0013

- Preserve native `apps/android`, independent local profile/data and optional
  MSAL link; separate new React admin from legacy Flutter.
- .NET 10 isolated, SQL-backed authorization on every protected call, no SQL
  health checks, Pooling=false, asynchronous deletion and effective scheduling.
- First-ever approval auto-favourites; explicit later null stays null.
- New completion routes, canonical workout schema and strict request field
  allow-lists are contract decisions, not implementation acceptance.

## Human/environment approvals required before deployment

Update: the user approved and completed infrastructure-only deployment in the
provided subscription, an exclusive resource group, West Europe hosting and
North Europe SQL fallback. See the [actual record](milestones/online-azure-dev-foundation.md).
The table distinguishes inputs originally required; customer identity, privacy,
CI and application gates are **still outstanding**. Resource existence does not
mean those approvals were obtained.

| Gate | Needed non-secret input / decision |
| --- | --- |
| Deployment consent | Whether to deploy billable Azure resources at all; budget owner and explicit hard-stop SQL/no-SLA acceptance. |
| Azure scope | Subscription/workforce tenant, region/capacity/free-offer slots, resource names and authorized RBAC operator. Proposed West Europe is not verified. |
| Identity | External ID customer tenant/issuer/geography, API audience/scope, SPA/Android client IDs and exact redirects; administrator/consent owner. |
| Privileged bootstrap | First admin's immutable customer-tenant + oid, SQL admin group and operator; never select by email or first sign-in. |
| Delivery/assurance | Approved invite mail provider and verified-address tenant flow; no successful grant or "sent" fallback when not configured. |
| Privacy | Controller approval for audit/backup/outbox/subject-suppression retention, legal basis, External ID deletion permissions and restore erasure process. |
| CI/network | Azure DevOps organization/project, restricted federated service connection, SQL network egress policy and SWA deployment-token mechanism. |
| Production service | Custom domains/DNS, CSP/CORS allow-list, region residency scope, MFA capabilities/licensing and operating owner. |

These are not resolved by reading public documentation or installing tools.
P1 can produce local reviewed templates only after P0 closes, but cannot be
called integrated/complete without actual authorized identities/resources and
the corresponding foundation checks. P2 is gated on that closure.

## Evidence not yet available

Real SQL filtered-index/race tests; customer Entra JWT/role matrix; API/Admin/Android club
implementation; live seed; CI run; API headers; private cache revocation;
physical/offline integration; measured SQL pause/cost; production security review.
The existing Android GPS/share acceptance has its own documented remaining gates.

Admin update: the user approved and received the [gated React deployment](milestones/online-admin-web.md).
Strict static-host headers and deployed bundle verification now pass. Real
customer identity, clubs API, SQL races and integrated management remain open.
