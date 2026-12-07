# OpenTraining+ 1.4.2

Version code: **8**

Prepared: **2026-12-04**

## Google Play release notes

```text
<en-GB>
- Restored optional Health Connect heart-rate and steps access.
- See today's steps, total steps for 7/30/90 days and average workout heart rate in Your training.
- Heart rate and steps are available again in imported activity details and shared summaries.
- A public website demo explains permissions and shows the measurements using labeled synthetic test data.
</en-GB>
<es-ES>
- Restaurado el acceso opcional a frecuencia cardiaca y pasos de Health Connect.
- Consulta los pasos de hoy, el total de 7/30/90 dias y la frecuencia cardiaca media al entrenar.
- El pulso y los pasos vuelven a los detalles de actividades importadas y los resumenes compartidos.
- La web incluye una demostracion de permisos y mediciones con datos sinteticos identificados.
</es-ES>
```

## Scope and compatibility

- Restores all five read-only Health Connect types and permission-scoped
  optional metrics. No write, background or extra history permission is added.
- Daily steps use provider source priorities; workout heart rate combines
  actual samples, excluding missing data and duplicate source timestamps.
- Permission denial/revocation/disconnect hides and clears affected summaries.
- Keeps database version 15, so installing over 1.4.1 does not downgrade or
  discard the database. Direct upgrades from 1.4.0 preserve cached metrics.
- Measurements already cleared by an installed 1.4.1 cannot be recovered
  offline; reconnect/refresh can reimport whatever Health Connect still makes
  accessible. The app does not claim to reconstruct inaccessible history.
- The public demo uses the signed 1.4.0 app and explicitly labeled synthetic
  source records through the real Health Connect API. It matches the restored
  functionality; it is not evidence of wearable accuracy or personal data.

## Submission

Use the signed version-code-8 AAB, not the reduced-scope version-code-7 bundle.
Restore HeartRate and Steps/StepsCadence in the Play Console declaration with
accurate user-facing justifications and the public demo URL. Approval is not
guaranteed. This task does not upload an app to Google Play.

## Verification, publication and signing

- **35 JVM tests passed:** 31 health/source/summary/Cooper tests and four
  app/public privacy parity tests.
- **33 Android 15 / API 35 instrumented tests passed:** 18 database/journal
  migration/persistence tests, three share-card metric/localization tests
  and 12 app permission/UI/navigation tests. The emulator initially contained
  obsolete version-8 fixture data; clearing only that isolated fixture allowed
  the clean app suite to pass. No unsupported legacy migration was introduced.
- Relevant database/health/workouts ktlint checks, share main-source ktlint,
  app detekt and `:app:lintRelease` passed.
- Original-key signed `:app:bundleRelease :app:assembleRelease` succeeded
  with R8 and resource shrinking.
- Both final manifests contain exactly the five intended Health Connect read
  permissions. Package/version `dev.trainingplus.journal`, `1.4.2` (8),
  original signing identity and 16 KB APK alignment were independently checked.
- Actual signed in-place upgrade from 1.4.1 to 1.4.2 preserved a synthetic
  local profile and opened the real Android consent dialog with all five
  types, including heart rate and steps after scrolling.

### Public demo

- Page: <https://opentrainingplus.opentrainingplus.workers.dev/health-connect-demo>
- Direct MP4:
  <https://opentrainingplus.opentrainingplus.workers.dev/assets/videos/health-connect-permissions-demo.mp4>
- Cloudflare Worker: `opentrainingplus`, default production environment.
- Deployed version: `8938f290-d491-4415-ad8d-5fa4b669eb10`.
- The existing site now includes the demo, five-language landing-page links
  and privacy text matching the restored app behavior.
- Six media-handler tests, repository checks and Wrangler deploy dry-run
  passed. The byte-range handler is restricted to video paths, streams
  without buffering whole videos, and uses verified asset-size metadata.
  Other assets continue to bypass Worker code. Media requests count toward
  standard Worker request usage; no new storage service was provisioned.
- Live checks verified page/disclosure/CSP, both video MIME types, correct
  206 byte ranges and full-range downloads matching original video hashes.
- Browser verification played the default MP4 (50.63 seconds, 900 x 1600)
  and successfully sought to 40 seconds. An annotated WebM is also available
  as a download/alternative source; MP4 is the compatibility-first default.
- Range support follows Cloudflare's documented
  [Static Assets limitation](https://developers.cloudflare.com/workers/static-assets/billing-and-limitations/#range-requests).

### Signed files

Both use the same original upload certificate as 1.4.0 and 1.4.1:
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`.

Files are in the ignored repository `build/` directory:

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.4.2-8-signed.aab` | 45,570,934 | `2A206AFCE7BDF755A75AB34EC146D4A26CAF8EB4FE023670172FB617FA11F67F` |
| `OpenTrainingPlus-1.4.2-8-signed.apk` | 84,062,762 | `1CDD2CD794F33CD2FB431B91F6A82D936C86606CA22E1EB14CF69F69DF6B1D0B` |

No signing key was replaced. No source commit, push or Google Play upload
was performed. The public Cloudflare website deployment was explicitly
requested and has been completed.
