# OpenTraining+ 1.2.0

Version code: **4**

Prepared: **2026-10-28**

## Google Play release notes

Each language block is under 500 characters.

```text
<en-GB>
- Share Health Connect workouts as summary images or videos.
- Cards include available activity metrics and source attribution.
- Review before saving or sharing; nothing is sent automatically.
- Health data stays excluded from data exports and AI prompts.
</en-GB>
<es-ES>
- Comparte entrenamientos de Health Connect como imágenes o vídeos de resumen.
- Las tarjetas incluyen las métricas disponibles y su origen.
- Revisa antes de guardar o compartir; no se envía nada automáticamente.
- Los datos de salud siguen excluidos de exportaciones de datos y prompts de IA.
</es-ES>
<ca>
- Comparteix entrenaments de Health Connect com a imatges o vídeos de resum.
- Les targetes inclouen les mètriques disponibles i el seu origen.
- Revisa abans de desar o compartir; no s'envia res automàticament.
- Les dades de salut continuen excloses de les exportacions de dades i prompts d'IA.
</ca>
<it-IT>
- Condividi gli allenamenti Health Connect come immagini o video riepilogativi.
- Le schede includono le metriche disponibili e la loro fonte.
- Controlla prima di salvare o condividere; non viene inviato nulla automaticamente.
- I dati sanitari restano esclusi da esportazioni di dati e prompt IA.
</it-IT>
```

## Scope and privacy

- Imported results expose the same share action in Home, history, result details
  and the saved-result view.
- Cards show measured distance, elapsed time and average pace when available,
  plus reported average/maximum heart rate, active calories and steps.
- Missing measurements remain absent; zero-valued readings remain zero.
- Health cards do not invent Rx divisions, workout prescriptions, GPS routes,
  kilometre splits or personal-record badges.
- Image and video creation are local. Saving to the gallery and sharing through Android's
  chooser are explicit user actions. The receiving app's policy applies.
- Health cards support the existing image and video backgrounds, camera/media
  selection, video trimming, audio controls and saved Studio preferences.
- JSON/CSV/exchange exports and AI exclusions are unchanged. No new health
  permissions, server connections or database migration are introduced.
- Updated the Health Connect explanation and in-app/public privacy policies.
  The website feature description is updated in all five website languages.

## Release status

- **55 automated tests passed**, with no failures or skips:
  - 10 Android tests covering imported-card projection, real PNG creation,
    image layouts/ratios and an encoded H264 MP4 with visible source attribution.
  - 34 Share Studio unit regressions.
  - 7 help/public-policy parity tests.
  - 4 health export/privacy exclusion tests.
- Changed-file Kotlin formatting checks and Share Studio debug lint passed.
- Release AAB/APK built with R8 minification and resource shrinking; release
  lint passed.
- Signed both artifacts using the original upload key. Independently verified
  both signatures and the original upload certificate, the APK manifest's
  application ID/version, and the AAB's embedded R8 mapping.
- Google Play bundle:
  [OpenTrainingPlus-1.2.0-4-signed.aab](../../apps/android/app/build/outputs/bundle/release/OpenTrainingPlus-1.2.0-4-signed.aab)
  (44,846,558 bytes).
  SHA-256: `121BD4954213A3D3A7A0752B16EADE4D136D7B0950E50A781072DCD46AC8AD17`.
- Direct-install APK:
  [OpenTrainingPlus-1.2.0-4-signed.apk](../../apps/android/app/build/outputs/apk/release/OpenTrainingPlus-1.2.0-4-signed.apk)
  (83,624,233 bytes).
  SHA-256: `CF509F6FDF11645A7A4ACAA981D176143A77EDABD703A79D10D216D5A6FAF1F8`.
- [Website](https://opentrainingplus.opentrainingplus.workers.dev/en/#health-connect)
  deployed to Cloudflare Worker `opentrainingplus`, version
  `81aaa7e4-a721-4c84-a5b2-35fa304c779b`. Verified all five localized feature
  pages at 390px/1280px without horizontal overflow, plus all five live policies.
- No Google Play upload or publication was performed. Physical Garmin/device
  compatibility remains a separate acceptance gate.
