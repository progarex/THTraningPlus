# OpenTraining+ 1.5.3

Version code: **14**

Prepared: **2026-12-11**

## Google Play release notes

Paste the block below into Play Console → Release → Release notes. Each
language is under the 500-character limit (en-GB 442, es-ES 471, ca 440,
it-IT 462).

```text
<en-GB>
- Competition recording now remembers your last setup on this device.
- Athlete name, category, timer type and duration, custom timers (Tabata, EMOM) with sounds, 10 s countdown, silent mode and video quality are restored.
- Timer and name overlays keep their position, size and background.
- The workout name isn't saved; workouts with their own timer (such as For Time, AMRAP) keep it.
- "Delete all local data" also clears the saved setup.
</en-GB>
<es-ES>
- La grabación de competición recuerda tu última configuración en el dispositivo y la restaura al abrirla.
- Guarda atleta, categoría, temporizador (también Tabata y EMOM), cuenta atrás de 10 s, vídeo silencioso y calidad.
- También posición, tamaño y fondo de los rótulos de nombre y temporizador.
- El nombre del entrenamiento no se guarda; los que tienen temporizador propio (p. ej. For Time, AMRAP) lo mantienen.
- «Eliminar todos los datos locales» también la borra.
</es-ES>
<ca>
- La gravació de competició recorda la darrera configuració al dispositiu.
- Es restauren atleta, categoria, tipus de rellotge, cronòmetre personalitzat amb sons, compte enrere de 10 s, vídeo sense so, qualitat i posició, mida i fons del rellotge i del nom.
- El nom de l’entrenament no es desa.
- Els entrenaments amb rellotge propi (com For Time o AMRAP) el mantenen.
- «Esborra totes les dades locals» també elimina aquesta configuració.
</ca>
<it-IT>
- La registrazione gara ricorda e ripristina l’ultima configurazione.
- Tornano atleta, categoria, timer (anche Tabata, EMOM, lavoro/riposo) e suoni, conto alla rovescia di 10 s, video senza audio, qualità, posizione, dimensione e sfondo di timer e nome.
- Salvataggio immediato; il nome dell’allenamento non viene salvato.
- Gli allenamenti con timer proprio (es. For Time, AMRAP) lo mantengono.
- «Elimina tutti i dati locali» cancella anche la configurazione.
</it-IT>
```

## Behavior

### Competition recording remembers the last setup

- The last setup is stored on the device (SharedPreferences
  `competition-settings`, one JSON value) and restored the next time
  competition recording opens. Every change is saved immediately.
- Restored: athlete name (stored only when it differs from the profile name, so
  a later profile rename still shows), category, count up / count down and its
  minutes, the custom main timer (Tabata, EMOM, work/rest) and its sounds, the
  last values typed in **Configure timer**, the 10-second countdown, silent
  video, video quality (when the camera supports it) and the position, size and
  background of both the timer and the name overlays.
- Not stored: the workout name.
- A workout that defines its own timer (For Time, AMRAP, phased EMOM/Tabata
  library workouts) still opens with that timer. The saved timer is replaced
  only when the athlete changes the timer on that screen.
- Missing, unknown or corrupt stored values fall back to defaults one by one.
- **Delete all local data** also deletes the saved setup, because it can hold
  the athlete's name and category.
- No database migration and no permission changes.

## Verification

- **55 competition JVM tests passed**, including 2 new tests for the saved
  setup (full round trip, and per-field fallback for corrupt values).
- Unit tests for all modules, release lint, ktlint and detekt passed. R8 and
  resource shrinking ran for the AAB and APK.
- **All 7 competition UI scenarios passed on Android 16 (API 36 emulator)**.
  The new scenario sets athlete, category, a Tabata timer with sounds off,
  silent video and non-default overlay position, size and background. It closes
  the screen, reopens it for a different workout, checks each choice was
  restored, then records a take and checks the saved attempt used them. In the
  full run, the existing paused-discard scenario failed on window focus while a
  one-time system bar hint was showing on the freshly booted emulator. It passed
  when rerun alone.
- A real **original-key signed 1.5.2 → 1.5.3 upgrade** installed in place on
  Android 16. The app reported 1.5.3 (14) and launched without a crash.
- APK and AAB are signed with the existing upload certificate. Package
  `dev.trainingplus.journal`, **1.5.3 (14)**, minSdk 26, targetSdk 36. APK
  16 KB alignment passed. Permissions are identical to 1.5.2.

## Signed artifacts

Original upload certificate SHA-256, unchanged:
`D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6`.

Files are in the ignored repository `build/` directory:

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| `OpenTrainingPlus-1.5.3-14-signed.aab` | 45,163,003 | `40DF8EFA3CEDF5B9BD9D07B87B94A845AF3CE0E8D72DE7DFF92E387A461E8401` |
| `OpenTrainingPlus-1.5.3-14-signed.apk` | 83,511,767 | `F8510DE45A71A95D6A8D576F4AE5A7889F34BAEE1934BFCE52ADBC6CED4D4527` |

The matching R8 mapping is `OpenTrainingPlus-1.5.3-14-mapping.txt`. Upload it
to Play Console with the AAB so crash reports are deobfuscated.

No commit, push or Google Play upload has been made.
