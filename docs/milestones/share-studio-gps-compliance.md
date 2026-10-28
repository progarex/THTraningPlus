# Share Studio and GPS permission / release strategy

Role: Release & Compliance Engineer

Policy review: 2026-10-22. Written before implementation.

## Decisions

- Foreground location only: request fine and coarse together, after an in-app
  explanation. Start a location foreground service from a visible Activity.
  A location FGS retains foreground location access when the display is locked;
  this use case does not require ACCESS_BACKGROUND_LOCATION.
- Declare FOREGROUND_SERVICE, FOREGROUND_SERVICE_LOCATION and a location-typed
  service. Request POST_NOTIFICATIONS separately on API33+. If denied, explain
  the missing drawer notification; Android's active-app indication is not the
  same as a granted notification permission.
- Use system Photo Picker and delegated camera capture. Do not request broad
  media/storage permissions. Gallery writes use MediaStore pending publication
  on API29+; older devices require an explicit legacy save permission or keep
  sharing through a content URI.
- Long video processing must be user-initiated, visible in a cancellable
  foreground notification. Declare mediaProcessing for API35+ and the
  compatible dataSync local-export type on older systems, with their required
  permissions. Do not use a location service for video encoding.
- No full-screen-intent permission. No automatic exercise detection or
  background-location permission. Battery advice is optional and nonblocking.
- No geographic tile request to an unspecified external provider. Routes,
  selected media and exports remain local until the user explicitly shares.

## Official sources checked

- [Android location permissions](https://developer.android.com/develop/sensors-and-location/location/permissions):
  active location FGS qualifies as foreground location with the display off.
- [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types):
  service types and type-specific permissions must match actual work.
- [Google Play foreground service requirements](https://support.google.com/googleplay/android-developer/answer/13392821):
  declare each type and provide user-triggered feature explanation and video;
  local file export/processing is listed under dataSync.

The app targets API36 (Android 16), the Google Play minimum for new apps and
updates from 2026-08-31. On large screens (smallest width 600 dp or more)
Android 16 ignores the competition recorder's temporary orientation lock; phones
still honour it.
OS sticky restart is not a promise after force-stop, reboot or OEM battery kill.

## External release checklist (not submitted)

Local export demonstrations recorded on 2026-10-27:

- [Data-sync demonstration (Android 14 / API34)](../../assets/store/review-videos/02-data-sync.mp4).
- [Media-processing demonstration (Android 16 / API36)](../../assets/store/review-videos/03-media-processing.mp4).

Both show user-selected video input, a user-triggered gallery export, continued
processing after leaving the app, the foreground notification with its cancel
action, successful gallery-save confirmation, and the Android share sheet.
The running service types were verified as dataSync (`0x00000001`) on API34 and
mediaProcessing (`0x00002000`) on API36. These are emulator recordings, not
physical-device sign-off or evidence of Play Console submission.

- [ ] Play Console location/media-processing declarations and demonstration video.
- [ ] Data safety answers reconciled with the actual distribution and enabled SDKs.
- [ ] Privacy text reviewed in English and Spanish.
- [ ] Physical field report: distance, locked gaps, battery and airplane mode.
- [ ] Full device matrix, video performance and golden-image approval.
- [ ] Reviewed workstream PRs and hosted green CI.
- [x] Candidate release notes in English and Spanish:
  [release notes](share-studio-gps-release-notes.md).
- [ ] Explicit QA sign-off after all acceptance gates pass.
