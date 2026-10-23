# Online cost model

Role: Tech Lead, based on the [cloud evidence handoff](handoffs/online-cloud-p0.md).
Status: design estimate, **not a verified EUR quote or €0–5 guarantee**.
Official service terms, eligibility and source links are in that handoff.

| Resource | Budget assumption / constraint |
| --- | --- |
| Flex Functions | Zero always-ready; shared subscription grant 250,000 executions / 100,000 GB-s monthly where eligible. Host storage remains metered. |
| Alternative Windows Consumption | Shared 1 million executions / 400,000 GB-s; compare measured .NET 10 Windows cold-start/duration against Flex before choosing. |
| SQL free offer | Per database 100,000 vCore-seconds + 32 GB data + 32 GB backup/month; up to 10 eligible new databases/subscription. Configure `useFreeLimit=true`, `freeLimitExhaustionBehavior=AutoPause`. |
| External ID | Core first 50,000 MAU free subject to billing aggregation; paid add-ons not assumed. |
| SWA Free | Static SPA only; direct external API calls, no Free BYO API linking/custom built-in auth; no SLA. |
| Storage | LRS Hot: 0.1 GB logos + 1 GB host/deployment, 10k writes/100k reads and 1 GB outbound illustration; all applicable meters counted. |
| Monitoring | Sample both host/worker; aim 0.3 GB/month, short retention and workspace cap; alert/cap lag means not a hard currency limit. |

Thirty thousand total dev/prod 2-GB, one-second nonoverlapping executions would
be roughly 60,000 GB-s. But 2,000 users × 4 calls/day × 30 days produces 240,000
executions and roughly 480,000 GB-s under the same simplified serial assumption.
SQL wake waits, host concurrency and other subscription apps change actual usage.

At the 0.5-vCore billing floor SQL's 100,000 seconds buys only 55.6 online
hours/month before CPU/memory increases. Ten isolated daily wakeups with a
15-minute idle tail cost at least 135,000 vCore-seconds/month before useful work.
Minute polls or protected sync can exhaust the grant with a small population.
`Pooling=false`, prompt disposal, no keepalives and no SQL health checks help;
they do not prove launch traffic fits.

## Guardrails and decision gates

- One development and one production environment share subscription-level grants.
- Obtain a dated EUR calculator export after choosing actual subscription/region.
  No dynamic price placeholder is treated as a zero price.
- Create €10 monthly budget notifications at 50/80/100%; configure SQL 70%-used
  alert per DB after verifying available metric names/dimensions.
- SQL hard-stop may make the app unavailable until next month. Switching to
  paid SQL continuation is **irreversible back to free-limit AutoPause under
  current offer rules**, and needs a separate owner decision.
- Budget alerts are delayed notifications, not automatic spending stops.
  Include monitoring, storage, egress, domain and CI costs rather than just API.
- Do not select a first SQL free-offer region before approval; it can constrain
  later free databases in that subscription. West Europe/Spain Central remain
  proposed, not verified capacity/residency.
- Measure SQL online duration, wake count, Functions GB-s and retries under
  representative dev traffic. Decide paid availability versus an ADR-backed
  alternative; never silently opt into overages or change datastore.

## Actual development deployment update

The user subsequently approved deployment. See the
[verified record](milestones/online-azure-dev-foundation.md).
West Europe rejected SQL provisioning; the explicitly approved North Europe
fallback succeeded. Free-limit SQL required **60**, not 15, idle minutes.
The 60-minute tail example above is therefore the active deployment assumption.
The resource-group budget is **USD 10** in the subscription billing currency,
with owner notifications at 50/80/100%; SQL 70%-usage metric alert is deployed.
Other resources remain in West Europe. No always-ready instances or paid SQL
continuation were enabled. The requested €0–5 range remains an optimization
target conditional on load/eligibility, not an acceptance result or guarantee.
