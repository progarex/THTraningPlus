# Single-app data migration verification

Producer: Migration Lead / Database Engineer.
Status: NOT EXECUTED; no migration or restore sign-off.

## Current evidence

P0 inspected source and ARM resource metadata only. The owner declined local
SQL installation. No source-table counts/checksums, SQL `.bacpac`, JSON/CSV data
exports, target import or local test restore have been produced in this phase.
The old database is not a test fixture and has not been queried or changed.
No “start fresh” decision or authorization to discard its contents was given.

| Data set | Old row count / checksum | New row count / checksum | Result |
|---|---|---|---|
| Clubs and ownership | Unknown / not taken | No target database | Unverified |
| Memberships, handle reservations and decisions | Unknown / not taken | No target database | Unverified |
| WOD definitions, publication state and versions | Unknown / not taken | No target database | Unverified |
| Logos | Unknown / not taken | No target database | Unverified |
| Users and account migration decisions | Unknown / not taken | No target database | Unverified |
| Authentication/session history | Unknown / not taken | No target database | Not portable as active sessions |

## Required before P2 import acceptance

1. Obtain the approved backup/export path and source access; do not open old-RG
   firewall rules or change configuration under its read-only scope.
2. Produce the `.bacpac` and per-table JSON/CSV export in protected storage,
   not in Git or public build artifacts; export redacted configuration too.
3. Record source and target table mapping, primary-key preservation, null/date/
   binary canonicalization and deterministic row ordering.
4. For each table compute exact row counts and SHA256 over the same canonical
   encoding. Record executable commands, timestamps and protected artifact
   locations; reconcile intentional transformations individually.
5. Re-create owners through Admin and migrate members with mandatory password
   reset. Never transfer legacy Entra IDs as usable credentials or carry active
   old bearer/refresh sessions into the replacement.
6. Test restore both backup forms into an approved local/CI SQL database and
   run integrity, authorization, membership and canonical-workout checks.

The counts/checksums above remain unknown until these operations actually run.
They are not inferred from historical seed scripts or mocked tests. P3 plus
verified backup restore and itemized written owner approval are still required
before deleting the old resource group.
