# 0003: Adopt Room without replacing existing journal data

## Context

Existing installations store a schema-2 JSON document in SQLite database
`journal.db`, database version 1. Document schema and SQLite schema versions
are different concepts. IDs are already referenced by frozen workout snapshots
and exported backups.

## Decision

Room owns the same database at SQLite version 2. An explicit 1-to-2 migration
rebuilds the snapshot table with Room's required non-null primary key and copies
the payload unchanged in the framework's migration transaction. New writes use
a Room DAO. Preserve the application ID, filename, legacy IDs, payload schema,
and existing snapshot/backup semantics.

No destructive migration/downgrade fallback is configured. Override the platform
open-helper corruption callback so damaged journals are not deleted by Android's
default handler. Integrity and open failures continue through the existing
visible repository error/retry state.

The integer singleton snapshot key is a storage-adapter key, not a new domain
entity ID. Existing UUIDs are preserved; UUIDv7 and normalized typed entities
belong to M1. Retain the existing repository singleton factory for test and
legacy compatibility; Hilt supplies that same instance to the ViewModel.

Commit exported Room schemas. Instrumentation tests must cover migration from
the exact original SQL, empty legacy databases, fresh installs, reopen/write,
unsupported versions and preservation of corrupted files. No network or account
is needed to open/migrate the journal.

## Alternatives

- Delete/reseed the database: rejected because it loses user data.
- Copy to a new filename: rejected because it requires coordinating two stores.
- Normalize the JSON in M0: deferred until M1 typed models and migration fixtures.
