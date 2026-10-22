# 0002: Reproducible toolchain and module boundaries

## Context

The existing application builds with Kotlin 2.1.20, AGP 8.9.2, Gradle 8.11.1,
JDK 17 and Android SDK 35. The new specification requests latest-stable versions,
but simultaneously replacing the toolchain and persistence makes regressions
harder to attribute.

## Decision

Temporarily retain that pinned toolchain for M0, with minSdk 26, documenting this
exception to the latest-stable requirement. Centralize dependency/plugin versions
in the version catalog and shared Android/Kotlin/Compose configuration in the
included build-logic build. Upgrade the toolchain in a separate validated change
before production distribution; SDK 35 is not claimed to be the latest stable.

Declare the full requested module graph. Model, domain, network and testing are
JVM modules; Android modules cannot be dependencies of model/domain. Feature
modules depend on domain and design system; only the app assembles features.
Empty feature modules are explicit M0 scaffolding, not implemented features.
Move legacy behavior into its module as its milestone supplies typed contracts
and regression tests, rather than mechanically moving tightly coupled JSON APIs.

New JVM libraries use JUnit5; Android instrumentation and existing app regression
tests retain JUnit4, as required by the Android/Compose runners.

## Alternatives

- Upgrade every dependency immediately: deferred to isolate migration risk.
- Keep ad-hoc dependency versions per module: rejected as unmaintainable.
- Move all features in M0: rejected because it bypasses milestone validation.
