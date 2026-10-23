# Frontend Engineer — P1 handoff

Status: implementation in progress. Ownership is `apps/web/src/client`,
`index.html`, `vite.config.ts`, `tests/client`, this handoff only.

## Integration

- Client imports DTOs from `../shared`; `/me` is flat.
- Public paths: `/brand/<originalSVGName>`, `/brand/fonts/*.woff2`,
  `/data/workout-library.json`. Build-generated CSP-safe validator import is
  `../generated/workout-validator.js`; parent owns generator/output.
- React + Radix Dialog only; no additional client package requests.
- No SQL/cloud execution, fake runtime accounts, persistent credentials or polling.

## Contract issues for Lead / Backend

- Existing/inherited canonical semantic validation rejects library workout
  `moore` (ROUNDS_REPS with a prescribed non-repetition movement). Observed by
  inspecting all 135 canonical prescriptions. Please align server/domain rules
  with canonical source rather than claiming all 135 pass.
- Approved membership DTO does not expose target account role. UI explains
  owner/admin reset prohibition and server must enforce it. Consider a safe
  `canResetPassword` projection if hiding ineligible reset controls is required;
  role must never be inferred from handles.
- Owner-assignment contract has no read endpoint or existing-assignment
  projection. UI explicitly labels complete replacement, requires selecting all
  desired owners and a separate replacement acknowledgement; it never pretends
  to know current assignments.

## Verification

Dependencies installed per Lead handoff. Targeted `tsc.cmd -p
tsconfig.client.json --noEmit` attempted but this agent shell PATH has no
`node.exe` (`"node" is not recognized`). Standard Program Files/local runtime
locations and project tree contain no Node executable. Lead: please document
the existing portable Node executable path so client checks can run; no new
runtime was installed. VS Code Problems reports no client errors, which is not
a replacement for actual strict compiler execution. SQL/E2E/browser evidence
is not claimed.
