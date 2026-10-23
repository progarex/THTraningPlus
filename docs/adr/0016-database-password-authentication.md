# ADR 0016: Database-backed username/password access

Status: Accepted by explicit user decision, 2026-10-22.

## Context

The user explicitly rejected creating a customer tenant and requested username
and password stored in the existing database. This supersedes the External ID
requirement in ADRs 0013 and 0015 for the active development deployment. No new
tenant, workforce substitution, identity registration or consent is authorized.

## Decision

- Provide `/auth/register`, `/auth/login` and `/auth/logout` on the real API.
  Registration creates only a normal user; neither the first registrant nor a
  client-supplied field can grant administration or ownership.
- Store usernames and salted adaptive password **hashes**, never plaintext or
  reversible passwords. Use the supported ASP.NET Core Identity password hasher
  with PBKDF2-HMAC-SHA512 and at least 210,000 iterations, including hash upgrades.
  Registration passwords are 12–128 characters, without composition rules.
- Normalize ASCII usernames by trimming/invariant lowercase. Passwords are not
  trimmed, normalized or logged. Credentials are never idempotency receipts.
- Issue cryptographically random 256-bit opaque bearer tokens. Persist only
  SHA-256 token hashes in SQL, with user association, one-hour expiry and
  revocation. Every protected request verifies the session and current database
  user/roles before returning data, cached responses or mutation replays.
- Browser and native clients keep session tokens only in memory. Reload/process
  death requires sign-in again. Passwords are never retained after submission.
  This intentionally avoids third-party-cookie dependence and refresh-token
  infrastructure in the initial cross-origin deployment.
- Use generic login failures, equivalent dummy hash verification for unknown
  usernames, persistent account lockout and durable sign-in/registration rate
  limits shared across Function instances. Do not trust arbitrary forwarded IPs
  for a rate-limit identity; do not log credentials, sessions or raw IPs.
- A privileged operator explicitly promotes an identified account to bootstrap
  the first administrator. There is no public bootstrap route, default password,
  first-user grant or committed credential. Subsequent administration remains
  database-authorized and audited.
- Unverified email addresses cannot establish identity or grant ownership.
  Email-invitation workflows remain explicitly unavailable until verified-email
  delivery and account binding are implemented. No mail success is fabricated.
- Existing local Android profiles, results, PRs and GPS remain offline and are
  separate from online username/password accounts.

## Consequences and verification

No additional paid identity resource is required. The application now owns
password security and recovery; password reset and verified-email workflows are
not claimed complete. Test registration non-escalation, wrong/unknown credentials,
rate limits, password hashing, expiry/revocation, disabled accounts, account
switching, and current cross-club roles. Verify a real authenticated club-creation
round trip against SQL and both public clients, without publishing test secrets.
