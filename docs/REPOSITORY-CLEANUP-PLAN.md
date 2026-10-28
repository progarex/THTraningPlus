# Repository cleanup: approved scope and execution record

Prepared and executed: 2026-10-28. Baseline: `5d26a7e`.

The owner approved execution, then explicitly narrowed the plan:
**do not touch the Android app, rebuild it or release it.**
That instruction supersedes the earlier proposal to remove native online code.

## Protected boundary

- Every tracked and existing local file under `apps/android` is preserved,
  including source, tests, module READMEs, runtime Markdown, Gradle configuration,
  schemas, versions, local configuration and signed build outputs.
- No Gradle/build/device-test command, version bump, release upload or publish.
- The static website, its Worker configuration and visual/content/legal source
  assets are preserved. No deployment, Git push or remote-resource deletion.
- The original upload key and private credentials outside Git are untouched.
- Native club/account code stays default-disabled. Removing it, its flags or
  serialized historical provenance requires a separate Android task/release.

## Authorized changes

1. Write a full [app/operations guide](APP-GUIDE.md), standalone
   [Android](prompts/RECREATE-ANDROID.md),
   [website](prompts/RECREATE-WEBSITE.md) and
   [online-platform](prompts/RECREATE-ONLINE-PLATFORM.md) recreation prompts,
   plus [milestones](MILESTONES.md).
2. Replace the contradictory root README with a concise canonical index.
3. Keep only Android-focused development/release GitHub workflows. Remove web,
   Flutter, backend, database and cloud automation. The signed release workflow
   stays manual and reuses the original protected upload signing configuration.
4. Remove external `apps/web`, `apps/admin-web`, `apps/admin`, `apps/mobile`,
   `backend`, `infra`, legacy Dart `packages`, obsolete online `tests`, root Azure
   pipeline and obsolete API configuration **after** documenting reconstruction.
5. Preserve the seed generator. Move its actual shared workout schema out of
   retired `contracts` and give Ajv an explicit tooling dependency instead of
   resolving it through the deleted admin frontend. Validate in read-only mode.
6. Consolidate obsolete Markdown into the canonical guides; move release notes
   to `docs/releases` without rewriting historical claims. Preserve runtime
   Markdown and licensing, plus compatibility pointers from untouched Android
   comments (`docs/online-feature.md`, `assets/BODY_MAP.md`).
7. Remove confirmed zero-byte scratch files and the generated root program
   listing; stop tracking repository-local Cloudflare cache, retaining a local
   ignored copy rather than disrupting authentication.

## Preservation rationale

The baseline had 100 tracked Markdown files, 10 YAML files and two mixed-purpose
GitHub workflows. Historical documents describe superseded implementations and
contradictory catalog sizes. This cleanup replaces them rather than creating
another obsolete archive. Git history retains the original evidence.

Club models are embedded in historical Android result/workout snapshots;
deleting them casually could break strict serialization. No Android refactoring
is included. Likewise, optional map downloads, Health Connect and Play purchases
are not the retired online club service.

The source Health Connect prompt, all native module READMEs, the app's complete
schema history, body-map geometry, fonts/licenses, OCR notices, original content,
store materials and release artifacts remain available.

## Verification without rebuilding

- Parse both remaining workflow YAML documents; validate Android-only jobs,
  manual release gating, existing working directories and shell syntax.
- Check canonical Markdown links and retained website assets/links.
- Check seed generation with `--check`, not generation into Android assets.
- Require zero Git diff/staged changes under `apps/android`.
- Compare Android's baseline tree hash:
  `a02566660fb7b59a3023350e0bdecdcd67c1ef83`.
- Confirm the site/config have no diff and prepared 1.2.0 AAB/APK SHA-256 values
  are unchanged. Existing ignored Android output is not cleaned.
- Run Git whitespace validation. Do not equate these repository checks with a
  fresh Android build/device/physical-provider acceptance run.

## Completion

The implemented result and remaining product gates are recorded in
[milestones](MILESTONES.md). No commit, push, deployment or new application release
is part of this cleanup.
