# Online platform runbook

## Current replacement: 2026-10-23

Producer: Lead Architect / Orchestrator.
Status: local implementation and operational procedure; **not a deployed
service or completed handover**. ADR 0019 and
[phase gates](milestones/singleapp-phase-gates.md) are authoritative.
Historical Functions/SWA/External ID procedures below are superseded and must
not be used to deploy the replacement. The owner reports previous resources
deleted; only `rg-opentrainingplus` is in scope.

### 1. Owner bootstrap and deployment prerequisites

1. Complete local P1 checks, actual SQL integration and target endpoint parity.
2. The subscription owner signs in with `az login`, selects the intended
   subscription and runs the reviewed `infra/bootstrap.sh` procedure. Run it
   in Bash (for example an already available approved shell), not by changing
   system-wide execution policy. Supply the chosen EU region and federated
   CI issuer/subject/audience inputs required by the script.
3. The owner, not the application runtime, creates the RG and deployment
   identity. Contributor is scoped to this RG only. Federation has no client
   secret; CI service connection configuration must match the exact claims.
   Tenant application creation and RG role assignment need owner permissions.
4. Preview the minimal Bicep deployment and verify the F1 Linux/free-SQL offer
   in the actual subscription/region. A budget is an alert, not a spending cap.
   Do not substitute paid resources when a free offer is unavailable.
5. Configure system-assigned Web App identity and a separate SQL migration
   principal. A SQL administrator maps the Web App identity as a contained user
   and grants only the repository runtime role. Azure RBAC does not grant SQL
   data access. Never run migrations with the runtime identity.
6. Supply token-signing key material and the app-key HMAC pepper through secret
   pipeline variables/App Service app settings, never source, command output,
   chat, screenshots, build arguments or the SPA. Generate at least 32 random
   bytes for each secret and retain recovery material in the owner's approved
   secret store. SQL production authentication is managed identity only.
7. Build/test/package on Linux x64 so Argon2/sharp native modules match hosting.
   Verify the ZIP checksum, deploy the single artifact, run reviewed migrations
   and seed the canonical 135-row workout library through the migration path.
   The existing build-only pipeline is not a configured deployment connection.
8. Verify HTTPS, database permissions, cache readiness and live application
   behavior before declaring P2 complete. Never query SQL from health probes.

### 2. First administrator

After the migration has actually run, execute `npm run create-admin` from the
approved application/maintenance environment. Consult the command's required
environment variables in the application README/CLI. The owner supplies a
unique username and one-time password through excluded process/CI secrets;
there are no default credentials, automatic first-user admins or public
bootstrap endpoints. Do not echo the password. Clear one-time secret variables
after successful creation and verify the first login/forced-change policy.

### 3. App keys and readiness

- Sign in as Admin, open **App keys**, create a labelled key and copy the
  shown-once secret directly to the Android CI secret/excluded local Gradle
  configuration. Never place it in the web build or a committed properties file.
- At most two keys can be active. Deploy a build using the replacement key,
  verify adoption, then revoke the old key. Keep separate flavour keys within
  the approved key-count policy; more simultaneous flavours need a design
  decision rather than silently bypassing the two-key limit.
- SQL stores only peppered HMAC digests. The local process snapshot includes
  revoked keys for distinct APP_KEY_REVOKED errors. Key administration updates
  it after commit; lazy non-status refresh has a ten-minute interval.
- `/api/app/v1/status` reads only this snapshot and requires an app key.
  Missing/invalid keys fail before SQL. A cold/empty snapshot fails closed.
  Verify the explicit startup/admin warm-up path and record readiness; do not
  implement a status-triggered SQL fallback or timer.
- Last-used data may be buffered; document the implementation's flush interval.
  Never use last-used reporting as justification for SQL access from `/status`.

### 4. Password resets and account disable

Admins reset Club Owners. An owner resets only MEMBER accounts approved in
their own club, not privileged accounts that happen to have a membership.
Temporary passwords are shown once, force a change and invalidate previous
sessions/token families. Transmit them through an approved private channel.
Users change their own password; no email-reset service is provisioned.
Confirm generic login failures, 10-attempt/15-minute lockout, rate limits and
password-free AuthEvents. Disabling an account must deny existing credentials
through fresh SQL authorization, not merely hide UI.

### 5. Signing-key and pepper rotation

- Signing keys: add a new random key to the configured key set, select its key
  ID for new JWTs, retain old verification material only for the documented
  access-token lifetime, then remove it. On compromise revoke affected SQL
  sessions/families; changing signing material alone does not erase refresh
  credentials. Verify the active configuration before restarting the Web App.
- Pepper: existing digests cannot be rehashed without plaintext app keys.
  Either securely re-enter the active key material in an approved maintenance
  procedure or intentionally revoke/reissue keys and coordinate an Android
  update/outage. Do not replace the pepper and claim old digests still work.
  Clear/reload process caches and verify that revoked keys stay denied.
- Web cookie/session state is independent of Android JWTs. Logout must revoke
  SQL state. Every authenticated browser write requires exact Origin and its
  session-bound X-CSRF-Token.

### 6. Quota exhaustion and upgrades

Follow the verified [cost model](finops/cost-model.md). Alert at 70% of monthly
SQL free compute and at 50/80/100% of the EUR 5 RG budget. Never infer EUR 0 from
an empty cost query, a free SKU, or an unelapsed 48-hour window.

If SQL reaches the free allowance with **pause until next month** enabled,
keep Android fully offline and show explicit availability errors; do not run
keep-alives, unbounded retries or silently enable paid overage.
The owner may approve switching to paid serverless after a current estimate
and budget/currency review. Verify the actual hard-stop/billing setting before
the change. Likewise F1 to B1 needs explicit paid approval for CPU/custom-domain
needs, a current regional price and validation of TLS/Always On behavior.
Neither upgrade is automatically built or deployed.

### 7. Backup, restore and credentials handover

Use an approved maintenance workstation with SQL export tooling to export a
`.bacpac` through its SQL identity/network access. Keep the export encrypted
outside the repository; a bacpac may contain personal data and password hashes.
Do not create an Azure Storage account merely to export. Restore into a
separate approved SQL environment and compare row counts, constraints, runtime
permissions and canonical-library count before calling the backup usable.
Reapply erasure/revocation history after a restore; never restore access by
accident. Record the tested recovery procedure and retention/deletion policy.

Handover includes the HTTPS URL, RG/region, federated CI connection identifiers,
SQL administrative recovery procedure, secret-store ownership, shown-once
app-key custody, first-admin delivery acknowledgement, rotation dates and
test/48-hour reports. Use approved private channels; never put actual passwords,
app keys, signing keys, pepper or refresh tokens in this document. Obtain actual
QA/Security sign-offs only after deployed and Android acceptance evidence.

---

## Historical procedures (superseded; not current deployment instructions)

Role: Tech Lead. Development infrastructure is now deployed; application and
customer identity procedures below are still planned, not completed.
See the [deployment record](milestones/online-azure-dev-foundation.md).
The [React admin](milestones/online-admin-web.md) is now published with the
approved setup gate. `infra/azure/Deploy-Admin.ps1` builds/publishes the SPA to the
existing Free host; `Verify-Admin.ps1` checks actual security headers and deployed
asset hashes. Deployment tokens stay in temporary process environment only.
Configure public customer-tenant identifiers at build time, then rebuild; do not
assume SWA app settings inject variables into already built static assets.
Use the cloud handoff for bootstrap prerequisites and current official sources.

## Provisioning / release order

1. Approve subscription, region/residency, cost policy, External ID registrations,
   verified-email flow and privacy retention. Never paste secrets into chat.
2. Provision isolated dev resources using reviewed IaC and federated Azure
   DevOps identity; validate actual free-offer settings before accepting SQL.
3. Workforce SQL administrator creates contained runtime/migration identities;
   Azure RBAC alone grants neither SQL permissions nor directory lookup.
4. Apply reviewed migrations through the migration identity, not API startup.
   Bootstrap only the approved pre-existing External ID subject, once, with
   guarded row-count checks/audit. Never "first signed-in user is admin".
5. Deploy standalone API and static admin with environment-specific authority,
   audience, redirects/CORS/CSP; configure Android public-client redirects.
6. Seed one synthetic club, one owner, three members and 14 days of WODs from
   the authorized library. Never use real personal data or fixed passwords.
7. Execute real auth matrix, SQL races, online/offline/account switching and
   deployed browser/device E2E before P3 closes. Seed/mock success is not proof.
8. Run P4 security, privacy/restore, cost/cold-start and regression gates before
   production approval. Retain sanitized versioned evidence.

The current infrastructure templates/scripts are under `infra/azure`.
`Deploy.ps1` previews by default and needs `-Apply`; pass explicit subscription,
SQL administrator and approved SQL location. `Bootstrap-RuntimeSql.ps1` maps the
runtime MI with scoped SQL permissions and removes temporary operator networking.
`Verify.ps1` checks live settings; no SQL keepalive or periodic query is used.
Windows default script restrictions were handled with process-only
`powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File ...`, not a
machine/user execution-policy change. Respect any organization-enforced policy.

## Incidents

- **SQL waking:** return explicit retryable 503/Retry-After; UI keeps cached data.
  Check platform pause/resume state, not repeated SQL keepalive probes.
- **SQL free quota exhausted:** show service unavailable with offline fallback;
  do not automatically switch to paid billing or spin unlimited retries.
- **Revoked/disabled account:** API denies even cached/304/replay requests; clear
  restricted online device caches. Local training is not deleted.
- **Leaked invite:** revoke digest/relationship as needed, rotate affected keys,
  inspect sanitized audit and reissue after address assurance. Never paste token.
- **Cursor key rotation:** include key ID, keep previous verify key for at most
  token TTL, issue with current key; store shared secrets in approved secret
  storage accessible by MI, not source or per-instance ephemeral memory.
- **Deletion failure:** normal access stays revoked; durable job retries safely,
  exposes own privacy status, and alerts without PII. No JIT re-creation.

## Backup, rollback and privacy

SQL hard-stop offer backup retention is at most seven days; verify actual
settings. Restore to a separate approved database, reapply the restricted
erasure ledger, validate permissions/invariants, then explicitly cut over.
Restore is not an implicit rollback of identity revocations or erasure.
Use forward-compatible database releases and reviewed down/restore procedures;
never automatically run destructive down migrations against production.

## Local contract tooling

Node 24 LTS and npm are required. From `contracts`, run `npm ci`, `npm run check`,
`npm run lint` and `npm run generate`. `npm run mock` binds design-only Prism to
127.0.0.1:4010. It has no real identity/SQL/authorization semantics and must never
be exposed publicly or treated as acceptance evidence for those behaviors.
`npm run sync:workout` updates generated OpenAPI workout schemas after an
intentional canonical schema change; rerun validation and ADR/version review.
