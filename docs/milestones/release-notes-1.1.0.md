# OpenTraining+ 1.1.0

Version code: **3**

Prepared: **2026-10-28**

These are release notes for the Android build, not confirmation of publication
to Google Play. Each localized What's new block is limited to 500 characters.

## Google Play - English (en-GB)

```text
- Optional Health Connect imports from compatible wearable apps.
- Automatic journal workouts with source, heart rate, calories and steps when available.
- Running best efforts and longest-run records, with estimated times clearly labelled.
- Simpler Results tabs and import management in Settings.
- Language dropdown and expanded Catalan/Italian workout and program translations.
- Health imports stay on-device and out of exports, sharing and AI.
```

## Google Play - Español (es-ES)

```text
- Importación opcional mediante Health Connect.
- Entrenamientos automáticos con origen, pulso, calorías y pasos disponibles.
- Récords de carrera por distancia y carrera más larga; tiempos estimados identificados.
- Resultados simplificados e importaciones en Ajustes.
- Selector de idioma y más traducciones de entrenamientos y programas al catalán e italiano.
- Datos de salud solo en el dispositivo, fuera de exportaciones, contenido compartido e IA.
```

## Google Play - Català (ca)

```text
- Importació opcional amb Health Connect.
- Entrenaments automàtics amb origen, pols, calories i passos disponibles.
- Rècords de cursa per distància i cursa més llarga; temps estimats identificats.
- Resultats simplificats i importacions a Configuració.
- Selector d’idioma i més traduccions d’entrenaments i programes al català i italià.
- Dades de salut només al dispositiu, fora d’exportacions, contingut compartit i IA.
```

## Google Play - Italiano (it-IT)

```text
- Importazione opzionale con Health Connect.
- Allenamenti automatici con fonte, frequenza cardiaca, calorie e passi disponibili.
- Record di corsa per distanza e corsa più lunga; tempi stimati identificati.
- Risultati semplificati e importazioni nelle Impostazioni.
- Menu lingua e più traduzioni di allenamenti e programmi in catalano e italiano.
- Dati sanitari solo sul dispositivo, esclusi da esportazioni, condivisione e IA.
```

## Behavior and compatibility details

- Runs and trail runs with measured distance become Free run; walking becomes
  Walk. Other activities reuse a compatible same-name workout or create a
  duration-only workout. Missing scores are never invented.
- Personal Bests can use source laps and detailed distance intervals for
  shorter-distance records inside longer runs. Interpolated times are labelled
  as estimates. Whole-run averages alone do not generate shorter-distance PRs.
- Available supplementary readings are average heart rate, maximum heart
  rate, active calories and steps, including non-running activities.
- Import management is in Settings > Health Connect. Results retains List,
  Calendar and Personal Bests. The top refresh/status icon remains available.
- The language dropdown offers English, Spanish, Catalan and Italian.
  Expanded translations do not imply that every application surface is fully
  localized.
- Connectivity is optional, read-only and local. Garmin and other wearable
  support depends on the source app publishing compatible Health Connect
  records. Source apps may use their own cloud services.
- Physical-device Garmin/provider validation and the remaining localization,
  accessibility and publishing checks are tracked in the
  [implementation milestone](health-connect-localization.md).

## Local release build verification

- Release AAB and APK built successfully with R8 minification and resource
  shrinking. Release lint passed.
- Verified application ID `dev.trainingplus.journal`, version name `1.1.0` and
  version code `3` in the signed APK manifest.
- The AAB contains the base manifest and embedded R8 obfuscation mapping.
- Recovered the original upload keystore from the project-adjacent keys
  directory and signed both artifacts. No replacement key was generated.
- Independently verified the AAB JAR signature and APK Android signature.
  Both signer certificates match the upload certificate used for the first
  signed release.
- Confirmed every original archive entry is byte-for-byte unchanged after
  signing: 855 AAB entries and 848 APK entries. Only signing metadata was added.
- Google Play upload artifact:
  `apps/android/app/build/outputs/bundle/release/OpenTrainingPlus-1.1.0-3-signed.aab`.
- Direct-install artifact:
  `apps/android/app/build/outputs/apk/release/OpenTrainingPlus-1.1.0-3-signed.apk`.
- Use these versioned signed files, not the earlier unsigned outputs.
  No Google Play upload or acceptance has been performed.
