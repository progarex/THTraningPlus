#!/usr/bin/env bash
# Run once after run.sql in the same disposable database. Uses standard PG*
# connection variables. No additional packages, files, or extensions required.
set -euo pipefail
sql() { psql -X -qAt -v ON_ERROR_STOP=1 "$@"; }
first=""
second=""
cleanup() {
  for pid in "$first" "$second"; do
    if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then kill "$pid"; fi
  done
}
trap cleanup EXIT
wait_for() {
  local expression="$1"
  for ((attempt = 0; attempt < 100; attempt++)); do
    if [[ "$(sql -c "$expression")" == "t" ]]; then return; fi
    sleep 0.02
  done
  echo "Timed out waiting for concurrent transaction" >&2
  return 1
}
claims='{"sub":"00000000-0000-0000-0000-000000000004","email":"member@example.test"}'
app_a="backend_sync_a_$$"
app_b="backend_sync_b_$$"
PGAPPNAME="$app_a" sql -c "
  BEGIN;
  SET LOCAL ROLE authenticated;
  SET LOCAL request.jwt.claims = '$claims';
  SELECT public.mutate_training('10000000-0000-0000-0000-000000000006',
    '20000000-0000-0000-0000-000000000002','session',0,'{\"name\":\"first\"}');
  SELECT pg_sleep(3);
  COMMIT;" >/dev/null &
first=$!
wait_for "SELECT EXISTS (SELECT FROM pg_stat_activity
  WHERE application_name='$app_a' AND wait_event='PgSleep')"
PGAPPNAME="$app_b" sql -c "
  BEGIN;
  SET LOCAL ROLE authenticated;
  SET LOCAL request.jwt.claims = '$claims';
  SELECT public.mutate_training('10000000-0000-0000-0000-000000000007',
    '20000000-0000-0000-0000-000000000003','session',0,'{\"name\":\"second\"}');
  COMMIT;" >/dev/null &
second=$!
wait_for "SELECT EXISTS (SELECT FROM pg_stat_activity
  WHERE application_name='$app_b' AND wait_event_type='Lock')"
sql -c "SET ROLE authenticated; SET request.jwt.claims='$claims';
  SELECT test.ok((SELECT count(*)=0 FROM public.pull_training(4)),
    'later sequence cannot commit before earlier sequence');" >/dev/null
wait "$first"; first=""
wait "$second"; second=""
sql -c "SET ROLE authenticated; SET request.jwt.claims='$claims';
  SELECT test.ok((SELECT array_agg(sequence ORDER BY sequence)=ARRAY[5,6]::bigint[]
    FROM public.pull_training(4)), 'concurrent cursor stream has no skipped events');" >/dev/null

alpha="$(sql -c "SELECT id FROM public.communities WHERE name='Alpha'")"
sql -c "SET ROLE authenticated;
  SET request.jwt.claims='{\"sub\":\"00000000-0000-0000-0000-000000000002\"}';
  SELECT public.set_member_role('$alpha','00000000-0000-0000-0000-000000000001','owner');" >/dev/null
app_a="backend_owner_a_$$"
app_b="backend_owner_b_$$"
PGAPPNAME="$app_a" sql -c "
  BEGIN; SET LOCAL ROLE authenticated;
  SET LOCAL request.jwt.claims='{\"sub\":\"00000000-0000-0000-0000-000000000001\"}';
  SELECT public.leave_community('$alpha');
  SELECT pg_sleep(3); COMMIT;" >/dev/null &
first=$!
wait_for "SELECT EXISTS (SELECT FROM pg_stat_activity
  WHERE application_name='$app_a' AND wait_event='PgSleep')"
PGAPPNAME="$app_b" sql -c "SET ROLE authenticated;
  SET request.jwt.claims='{\"sub\":\"00000000-0000-0000-0000-000000000002\"}';
  SELECT test.error('SELECT public.leave_community(''$alpha'')','23514');" >/dev/null &
second=$!
wait_for "SELECT EXISTS (SELECT FROM pg_stat_activity
  WHERE application_name='$app_b' AND wait_event_type='Lock')"
wait "$first"; first=""
wait "$second"; second=""
sql -c "SELECT test.ok((SELECT count(*)=1 FROM public.memberships
  WHERE community_id='$alpha' AND role='owner'), 'concurrent owner departures preserve last owner');" >/dev/null

# Repeatable-read snapshots must not count an owner deleted after their snapshot.
sql -c "SET ROLE authenticated;
  SET request.jwt.claims='{\"sub\":\"00000000-0000-0000-0000-000000000002\"}';
  SELECT public.create_invitation('$alpha','owner@example.test') AS invitation;" >/dev/null
# Trusted fixture setup restores the departed owner without reusing an invite.
sql -c "INSERT INTO public.memberships(community_id,user_id,role)
  VALUES ('$alpha','00000000-0000-0000-0000-000000000001','owner');" >/dev/null
app_a="backend_owner_rr_a_$$"
app_b="backend_owner_rr_b_$$"
PGAPPNAME="$app_a" sql -c "
  BEGIN; SET LOCAL ROLE authenticated;
  SET LOCAL request.jwt.claims='{\"sub\":\"00000000-0000-0000-0000-000000000001\"}';
  SELECT public.leave_community('$alpha');
  SELECT pg_sleep(3); COMMIT;" >/dev/null &
first=$!
wait_for "SELECT EXISTS (SELECT FROM pg_stat_activity
  WHERE application_name='$app_a' AND wait_event='PgSleep')"
PGAPPNAME="$app_b" sql -c "BEGIN ISOLATION LEVEL REPEATABLE READ;
  SET LOCAL ROLE authenticated;
  SET LOCAL request.jwt.claims='{\"sub\":\"00000000-0000-0000-0000-000000000002\"}';
  SELECT test.error('SELECT public.leave_community(''$alpha'')','40001');
  COMMIT;" >/dev/null &
second=$!
wait_for "SELECT EXISTS (SELECT FROM pg_stat_activity
  WHERE application_name='$app_b' AND wait_event_type='Lock')"
wait "$first"; first=""
wait "$second"; second=""
sql -c "SELECT test.ok((SELECT count(*)=1 FROM public.memberships
  WHERE community_id='$alpha' AND role='owner'), 'repeatable-read owner race preserves last owner');" >/dev/null
echo "ALL BACKEND CONCURRENCY ASSERTIONS PASSED"
