# 0005: Preserve neutral branding pending authorized assets

**Status: superseded by [ADR 0006](0006-opentraining-brand-assets.md).**
The user supplied the OpenTraining+ asset pack and requested the new name.
The original decision below is retained as historical context.

## Context

The specification requires Terra Hybrid assets without approximations, but no
authorized brand-assets directory is present. The user explicitly selected
neutral Training+ branding until original assets and permission are available.

## Decision

Keep the Training+ name and existing purple/green Material 3 palette, extracted
into the shared design-system module. Support existing dark/light preferences;
never enable dynamic color. Do not draw a substitute Terra Hybrid logo or
represent these colors as official Terra Hybrid colors.

Authorized logos, fonts and color tokens are a blocker for branded acceptance,
not for offline infrastructure development. UI localization and accessibility
are implemented and tested as the individual feature screens migrate.

## Alternatives

- Approximate the logo: explicitly prohibited.
- Invent new brand colors: unnecessary and misleading.
- Block M0 on assets: unnecessary for neutral infrastructure.
