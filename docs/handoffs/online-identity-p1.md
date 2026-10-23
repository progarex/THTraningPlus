# Online identity P1 — customer tenant gate

## Paused for new architecture — 2026-10-22, 19:13 UTC

All prior implementation/provisioning work is paused. The new mission is **P0 discovery/design only**, targeting pure SPA plus configuration-only Data API Builder on scale-to-zero Container Apps with SQL RLS/procedures and no custom backend/Functions. The lead will establish fresh bounded tasks and phase gates; earlier identity/authentication recommendations below are historical, not permission to continue the previous stack. No cloud actions were taken by this identity task. Entra or changes outside `rg-opentrainingplus-dev` are human-run only; deletion requires written, itemized approval. Existing work is preserved, with no reverts or cleanup/deletions. The identity scripts remain unused.

## Decision update — 2026-10-22, 18:06 UTC

**Stopped; External ID provisioning is not approved.** The user explicitly chose simple username/password access and **no new tenant**. Do not create/configure CIAM, substitute workforce authentication, or run the registration/apply steps below. Discovery and guarded scripts remain unused historical preparation, not the approved authentication direction. The lead owns the authoritative contract/ADR for app-managed first-party password authentication and any separately bounded implementation follow-up; this identity task does not redesign it. Earlier bootstrap recommendations below are superseded by this decision. No directory write or grant was executed.

## Verified state (2026-10-22, 17:52 UTC)

**Customer login is not provisioned. Keep SPA/native sign-in and protected API configuration gated.** No identity creation, consent, role change, user enumeration, token output, credential-store access or secret retrieval was performed. The scripts below were not applied.

Read-only evidence from the signed-in Azure CLI:

| Check | Result |
| --- | --- |
| Resource subscription | `96db13cc-0d0b-45b7-816b-db6851d0be92` |
| Resource/workforce tenant | `b2d42847-620c-4247-8b50-f871e819963f` |
| ARM `GET /tenants?api-version=2022-12-01` | One accessible directory; `tenantType: AAD` |
| Graph `GET /organization?$select=id,tenantType,verifiedDomains` | Same tenant, `tenantType: AAD`; initial domain `cliberonagmail.onmicrosoft.com` |
| Graph applications, exact `startswith(displayName,'OpenTrainingPlus')`, selected IDs/name/audience only | Empty |
| Graph service principals, same exact prefix and selected metadata only | Empty |
| Direct directory role for the supplied signed-in object `0b34946d-fb3e-4fc8-a579-5cb48b9da89e` | Role definition `62e90394-69f5-4237-9190-012177145e10` at `/` (Global Administrator), **in the workforce tenant only** |
| Authorization policy | `allowedToCreateApps=true`, `allowedToCreateTenants=true` |
| ARM effective permissions on `rg-opentrainingplus-dev` | Includes `actions=["*"], notActions=[]` |

Graph explicitly distinguishes `AAD` (workforce), `AAD B2C` (legacy B2C), and `CIAM` (External ID customer) [1]. Neither workforce Global Administrator nor subscription/RG permissions imply rights in a different customer tenant. The evidence establishes **no accessible CIAM tenant in this account's current ARM directory list**, not that no customer tenant exists anywhere. No inaccessible directories, private users, mail, unrelated apps or credential files were scanned.

`az account tenant list` was deliberately not retried: its missing-extension interactive prompt is unnecessary. Windows `az.cmd` reparses unquoted Graph filter parentheses/ampersands; the scripts use the installed CLI's own `python.exe -IBm azure.cli` entry point when available, **not** Python credential-store access. Only official `az account show` / `az rest` operations are used.

## Exact human gate and least-privilege actions

1. **Lead/privacy/billing owner:** identify an existing genuine **External** customer tenant and grant the operator appropriate access there, or approve creation of a dedicated tenant. Supply its GUID, initial subdomain, owner/break-glass administrator, permanent country/region, and billing choice. No customer authority, issuer, client ID or customer user object ID can truthfully be filled from the workforce facts above.
2. **Tenant bootstrap administrator:** in Entra admin center, **Entra ID → Overview → Manage tenants → Create → External**. Select **Use Azure Subscription**, the resource subscription above and approved resource group (proposed existing `rg-opentrainingplus-dev`), then approved tenant name, globally available domain and country/region. The region cannot later be changed. Review billing and paid add-ons before Create; completion can take up to 30 minutes [2]. A 30-day trial is an explicit human alternative, not the production default. The published creation prerequisites include Tenant Creator and subscription/resource-group access; current workforce privileges are not the identified blocker—**tenant ownership, geography/domain and billing approval are**. Do not create legacy Azure AD B2C or configure workforce customer sign-in.
3. **Customer application owner:** use **Application Developer** (and ownership of the three new single-tenant applications), rather than assigning Global Administrator to deployment automation. The CLI's own delegated Graph access must also permit the operations: the current create-application reference lists `AppRegistration.Create`; the API-identifier PATCH and service-principal POST require delegated `Application.ReadWrite.All` [3–5]. Directory role and OAuth permissions are separate checks. Existing workforce CLI access does not establish either in CIAM. The scripts do not request/grant more permissions or mint app-only credentials. If customer-tenant CLI access is denied, use an approved delegated administrative session or configure the equivalent app manifests in the portal; do not grant `Directory.ReadWrite.All` as a shortcut.
4. **Parent and customer admin:** approve exact SPA redirect URI(s), Android package/signing hash, the `access_as_user` scope, and the apply change reference. Register **only** the three named apps below after that approval. A debug signing hash is not a Play App Signing release hash; approve the distribution certificate. Never export a signing key. Do not grant unrelated Graph permissions.
5. **Customer consent administrator:** using a time-bounded **Cloud Application Administrator** (or appropriate narrower custom role/approved consent policy), open **App registrations → each public client → API permissions → Grant admin consent** for **OpenTrainingPlus-dev-api / delegated access_as_user**. Record approval; this is tenant-wide consent for that delegated scope, not a backend role grant. Customer users cannot consent themselves [6]. No consent API is called by the scripts. No Graph `User.Read` is requested by these manifests; unlike portal samples, the apps do not call Graph for user profile data.
6. **Customer user-flow administrator:** create an approved **sign-up/sign-in user flow**, choose email one-time passcode or approved verified-email/password policy, minimal required attributes, and associate **both SPA and Android** registrations under the flow's **Applications** [7–8]. Use the appropriate External ID User Flow Administrator role where available for this configuration; avoid permanent broad roles. Registering an application alone does not activate customer sign-up. This task deliberately does not choose customer policy, provision users or add social identity-provider secrets.
7. **Parent/runtime owner:** consume the nonsecret journal values only after consent/user flow verification; complete the authorization-code + PKCE happy path with a real customer test account and scoped API call. First platform-admin approval must identify that customer's immutable `(tid, oid)` after sign-in/JIT creation, not the resource-tenant operator, email, first registrant or seeded club. Database authorization remains independent of tenant-wide delegated consent.

Do not enable ROPC, implicit tokens, client secrets on public clients, SWA built-in workforce authentication, fake development logins or app-only bearer tokens pretending to be users.

## Reproducible scripts

All files are under `infra\azure\identity\`; no deployment, admin, backend or Android files are changed by these scripts.

### 1. Repeat safe discovery (read-only)

From repository root:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\infra\azure\identity\Get-CustomerIdentity.ps1
```

This process-only execution policy is needed on the current Windows host; it does not alter machine/user policy. The default CLI is the supplied `C:\Users\CristianLiberona\.azure-tools\cli-2.91.0\bin\az.cmd`; `-AzPath` supports an explicitly selected installed CLI. The script uses selected metadata fields, exact prefix, max 100 matching registrations, no user-directory scan, no broad scope grant, and no token commands. Role inspection is limited to the supplied principal's direct assignments; group/inactive PIM roles are not inferred. In a new CIAM tenant supply its operator's object ID with `-PrincipalId`; the workforce object's ID is not transferable.

### 2. Authenticate to the approved CIAM tenant (human only)

After the administrator supplies the customer GUID, use the official CLI interactively:

```powershell
# Replace the placeholder; never run against the workforce tenant.
& 'C:\Users\CristianLiberona\.azure-tools\cli-2.91.0\bin\az.cmd' login --tenant '<APPROVED_CIAM_TENANT_GUID>' --allow-no-subscriptions --output none
```

Do not log token responses or use `account get-access-token`. CIAM does not need to host the workload subscription. CLI authentication here is a directory administration session, not an end-user mobile/SPA login. Repeat discovery against the selected context. Resource deployment work should explicitly use the workforce subscription/context again; registration scripts do not switch tenants or change subscription defaults.

### 3. Preview then approve/apply three registrations

Use approved real values, not the illustrative placeholders:

```powershell
$registration = @{
    TenantId = '<APPROVED_CIAM_TENANT_GUID>'
    TenantSubdomain = '<APPROVED_INITIAL_SUBDOMAIN>'
    SpaRedirectUri = @('https://<ACTUAL-SWA-HOST>/<EXACT-REDIRECT-PATH>')
    AndroidPackageName = '<ACTUAL_ANDROID_APPLICATION_ID>'
    AndroidSignatureHash = '<BASE64_SHA1_OF_APPROVED_SIGNING_CERTIFICATE>'
}
# Execute in a process where the reviewed scripts are permitted.
& .\infra\azure\identity\New-CustomerAppRegistrations.ps1 @registration
# ONLY after parent/admin approval; this changes the customer directory:
& .\infra\azure\identity\New-CustomerAppRegistrations.ps1 @registration `
    -Apply -ApprovalReference '<APPROVED_CHANGE_REFERENCE>'
```

Preview performs read-only account/organization, exact-name collision and public OIDC discovery checks, then prints manifests. It refuses the known workforce GUID, any type other than `CIAM`, a mismatched account/domain/issuer, wildcard/insecure callbacks or a non-SHA1 Android certificate hash. It does not create an app, user, grant, tenant or secret. Manifest scope IDs are newly generated for each preview; the persisted apply journal is authoritative.

Apply is separately guarded by `-Apply` and nonempty approval reference. It creates:

| Registration | Configuration |
| --- | --- |
| `OpenTrainingPlus-dev-api` | Customer-single-tenant; access token version 2; admin-consented **delegated** `access_as_user`; application ID URI `api://<API_CLIENT_ID>` |
| `OpenTrainingPlus-dev-admin-spa` | SPA platform, exact approved redirect URIs, delegated API scope; authorization code + PKCE, no credentials |
| `OpenTrainingPlus-dev-android` | Public client platform with `msauth://<package>/<URL-encoded-base64-SHA1>` callback [9]; delegated API scope, no credentials or password/device-code fallback |

Only those **newly created object IDs** receive an identifier URI PATCH or service-principal creation. There is no modify-existing, delete, consent, scope grant, app role, user-flow, user, directory-role or Azure RBAC operation. Existing exact names abort before any directory writes. The ownership marker is `OpenTrainingPlus.Identity.P1`; names/tags alone never authorize changing existing objects.

Apply records each successful app creation and service-principal ID in ignored `infra\azure\identity\generated\customer-identity.json`. It refuses an existing output journal. If a request fails, **do not delete the journal and rerun**: review partial `registrations` with the admin and reconcile precisely those IDs in the portal under a new approval. Graph has no cross-app transaction; no automatic cleanup deletes customer resources. A lost response after a successful server write can require exact-name discovery to recover the ID. `completed=true` means registration writes finished, **not** that consent, flow setup or end-user authentication passed.

### Configuration contract after apply

Use the journal's actual `tenantId`, `authority`, discovery-derived `issuer`/`jwksUri`, API `clientId`, and respective SPA/Android `clientId`. Public clients request `delegatedScope = api://<API_CLIENT_ID>/access_as_user`, plus appropriate OIDC scopes (`openid`, `profile`, `offline_access` as needed); no Microsoft Graph data permission is needed for that.

- MSAL authority: `https://<initial-subdomain>.ciamlogin.com/<CIAM-TENANT-GUID>`; configure that exact host as the known authority. Not `common`, `organizations`, `login.microsoftonline.com/<workforce-id>` or legacy B2C policy URLs.
- OIDC metadata: `<authority>/v2.0/.well-known/openid-configuration`; issuer/JWKS must resolve to the approved tenant. No genuine customer metadata could be fetched before the missing tenant decision.
- Backend validates discovery signatures, exact CIAM issuer and tenant, **API application client GUID audience for v2 access tokens**, expiry, and `scp` containing `access_as_user`; an ID token or token for Graph is not an API access token. API business roles/club membership come from the application database.
- SPA redirect and logout navigation must match the actual host/path and parent MSAL configuration. A SPA redirect is not an Android callback or a SWA `/.auth/login/aad` route. Add localhost only deliberately; HTTPS production URLs are mandatory.
- Android uses its own client ID and the exact signing certificate callback. URL-encoded hash belongs in the redirect URI; native intent-filter matching must follow the MSAL portal configuration. It is not a backend credential.

## Validation performed / remaining acceptance

`Test-IdentityScripts.ps1` passed **27 offline checks**: PowerShell parsing, CIAM/workforce/mismatched-tenant guards, v2/delegated-only manifests, exact SPA callbacks and Android package/SHA1 callback validation, absence of credential/implicit/app-only manifest settings, and refusal of apply without approval before any CLI call. Run:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\infra\azure\identity\Test-IdentityScripts.ps1
```

The persisted discovery script was executed successfully against the current account and produced the facts above. **No create/PATCH/grant execution, CIAM user-flow verification, live public-client login or delegated protected API success is claimed.** These depend on the explicit human gate. Parent must test login cancellation/error handling, PKCE callback, real delegated API success, wrong audience/tenant and expired-token rejection, signed-out denial, and unauthorized role/club denial before enabling protected features.

## Official references checked

1. [Graph organization tenantType](https://learn.microsoft.com/en-us/graph/api/resources/organization?view=graph-rest-1.0)
2. [Create an External ID external tenant](https://learn.microsoft.com/en-us/entra/external-id/customers/how-to-create-external-tenant-portal)
3. [Graph create application — delegated permissions and roles](https://learn.microsoft.com/en-us/graph/api/application-post-applications?view=graph-rest-1.0)
4. [Graph update application](https://learn.microsoft.com/en-us/graph/api/application-update?view=graph-rest-1.0)
5. [Graph create service principal](https://learn.microsoft.com/en-us/graph/api/serviceprincipal-post-serviceprincipals?view=graph-rest-1.0)
6. [Register an application; external-tenant admin consent](https://learn.microsoft.com/en-us/entra/identity-platform/quickstart-register-app)
7. [Create customer sign-up/sign-in flow](https://learn.microsoft.com/en-us/entra/external-id/customers/how-to-user-flow-sign-up-sign-in-customers)
8. [Associate applications with a user flow](https://learn.microsoft.com/en-us/entra/external-id/customers/how-to-user-flow-add-application)
9. [Mobile sign-in quickstart; Android package/signature platform configuration](https://learn.microsoft.com/en-us/entra/identity-platform/quickstart-mobile-app-sign-in)
10. [Configure delegated access to a web API](https://learn.microsoft.com/en-us/entra/identity-platform/quickstart-configure-app-access-web-apis)
11. [SPA authorization code + PKCE quickstart](https://learn.microsoft.com/en-us/entra/identity-platform/quickstart-single-page-app-sign-in?pivots=external)
