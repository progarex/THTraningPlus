# 0004: Enforce quality without unrelated legacy rewrites

## Context

The existing Android app has regression tests but no formatting/static-analysis
baseline. Large formatting rewrites would obscure the storage and DI changes.

## Decision

Apply ktlint to new library modules through convention plugins. Apply detekt to
the existing app using a committed baseline of existing findings; CI rejects
new findings. Do not claim the baseline represents resolved issues. New code
must not expand it without review. Baseline generation is a one-time development
step, not a CI step.

CI builds debug and R8-minified release, runs Android lint across modules,
existing JVM regression tests, JVM-library tests, detekt, ktlint, and Room/Compose
device tests on API 26 and 35. Export and commit Room schema changes and reject
unexpected schema drift. A release build is unsigned, not a distributable release.

Scoring/PR branch coverage, timer/GPS restoration, sync integration, share-card
screenshots, performance and battery measurements remain milestone-specific
gates. Configuring a runner does not count as executing tests or proving coverage.

## Alternatives

- Reformat/rewrite all existing code: rejected as unrelated churn.
- Disable quality gates until later: rejected because new modules need checks.
