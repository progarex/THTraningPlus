# Dashboard sprint test plan

Role: QA Lead

Written before implementation. A passing build alone is not sprint sign-off.

## Fixture matrix

- Thirteen valid score variants, using the original prescribed score types.
- Three-block strength total; capped attempt; modified result; tied/new PR.
- GPS route with endpoint privacy, no-fix recording and missing elevation.
- Midnight crossing and fixed historical zone; backdated manual result.
- Wednesday comparison: three current Mon-Wed vs two previous Mon-Wed,
  excluding previous Friday; zero baseline; en-US/es-ES/en-GB boundaries.
- Three calendar months, including four sessions on one day and empty days.
- Deterministic 2,000-session / 18-month dataset, debug only.

## Automated gates

| Area | Required assertions |
| --- | --- |
| Formatter | All 13 variants, both languages, units, three-block total |
| Search | Blank+category, toggle active to All, bilingual/accents, combined secondary filters, sort |
| Periods | Locale start, matching weekdays, rolling windows, zero-baseline deltas |
| Distance | GPS not double-counted; actual rounds; partial capped work; unknown distance excluded |
| Database | Additive migration, retained rows, idempotent backfill, indexed month query, aggregate updates |
| Share UI | Five visible entry points, correct ID, rotation, session deleted while open, airplane mode |
| Dashboard UI | Empty/populated, save updates, calendar navigation |
| Calendar UI | Month counts, day order, day sheet actions, deletion, midnight start day |
| Regression | Account gate, drafts, all score routes, offline PRs, GPS lock/recovery |

## Manual / performance matrix

Requested matrix: small phone, large phone and tablet/foldable; API 26/30/34/latest;
es-ES/en-GB/en-US; light/dark; 100%/200% font; online/airplane/flaky network.
Record each executed cell, not an implied Cartesian-product pass.

Measure chip results under 300 ms, share opening under 500 ms, and calendar
scrolling above 55 fps with the 2,000-session dataset. These require measured
device runs; an unmeasured value is NOT PASS. Check TalkBack and hardware
keyboard/D-pad navigation. Capture light/dark x ES/EN screenshots.

## Severity / sign-off

- P0: crash or data loss.
- P1: incorrect metrics/calendar counts, privacy leak or wrong share card.
- P2: layout/localization problem.
- P3: polish.

No sign-off with an open P0/P1. CI coverage >=90%, every released migration,
the requested screenshot tests, and the full device matrix must be reported
individually. Never label unavailable CI or untested physical devices green.
