# ADR 0010: Offline dashboard, instant filters, sharing and calendar

Role: Android Lead / Architect

## Decisions before implementation

1. The new sprint supersedes the search-text-required behavior. All means all
   workouts; category and secondary filters apply immediately. Text alone is
   debounced by 150 ms. Keep the authoritative seed unchanged (including actual
   category counts), and retain the approved conservative PR comparison rules.
2. Session means the existing frozen `TrainingResult`, not a second history
   model. Add indexed local date/zone and materialized numeric facts to Room.
   Existing manually chosen result dates take precedence during migration:
   old data has no reliable start/end timestamps and must not be relabeled by
   its save timestamp. Mark derived metadata. Never invent moving time or
   elevation where sensors did not capture it.
3. Week boundaries follow the full device locale (`WeekFields`), with the app's
   selected language used for labels. Week-to-date compares identical elapsed
   weekdays in the preceding week; rolling periods contain seven local dates.
4. Dashboard/calendar totals are SQL aggregates, not sums over decoded history.
   Indexed facts and historical PR flags are rebuilt transactionally after
   writes/deletes and by an idempotent, restartable migration backfill.
5. There is no existing share renderer/preset sheet in the current new-only
   Android tree. Build one reusable implementation in `:feature:share`; all five
   entry points use it. Render to private cache and grant read-only FileProvider
   access. Route sharing is opt-in and endpoint privacy applies before drawing;
   missing elevation is explicitly unavailable, never zero.
6. There is no deployed Azure Functions/session API or OpenAPI contract in this
   checkout. Document additive DTO compatibility without pretending a server
   backfill or deployed endpoint exists. Local behavior never waits on a server.
7. Keep the current checkout intact and implement on a sprint integration
   branch. Feature PR publication requires remote authorization and is not a
   substitute for local verification. Do not manufacture CI/physical-device QA
   results or claim the full device matrix from two available emulators.

## Feature implementation plan

| Feature | Entities / queries | UI | Main risk |
| --- | --- | --- | --- |
| Share | Result by ID; route points; shared score formatter | One action, preset/aspect sheet, native chooser | Route privacy, deleted results, overflow |
| Search | Combined saved query/category/filters/sort | Instant chips, secondary sheet, count, best result | Blank guard regression, state restoration |
| Home | Latest result Flow; period/day SQL aggregates | Last workout, deltas, seven bars, period toggle | Missing legacy timing, fair week comparison |
| Calendar | Indexed month/day aggregates and day results | Locale grid, bounded pager, day sheet, detail | Midnight/timezone stability, live deletion |

## Validation gate

Follow the test plan written before implementation in
[the sprint QA plan](../qa/dashboard-sprint.md). Unsupported or unexecuted
acceptance criteria remain open in the final report.
