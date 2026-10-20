\set ON_ERROR_STOP on
CREATE SCHEMA test;
GRANT USAGE ON SCHEMA test TO anon, authenticated;
CREATE FUNCTION test.ok(condition boolean, message text) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN IF condition IS DISTINCT FROM true THEN RAISE EXCEPTION 'FAILED: %', message; END IF; END $$;
CREATE FUNCTION test.error(statement text, expected_state text) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE caught boolean := false;
BEGIN
  BEGIN EXECUTE statement;
  EXCEPTION WHEN OTHERS THEN
    IF SQLSTATE <> expected_state THEN
      RAISE EXCEPTION 'wrong error for %: [%] % (expected %)', statement, SQLSTATE, SQLERRM, expected_state;
    END IF;
    caught := true;
  END;
  IF NOT caught THEN RAISE EXCEPTION 'statement unexpectedly succeeded: %', statement; END IF;
END $$;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA test TO anon, authenticated;

INSERT INTO auth.users(id, email) VALUES
  ('00000000-0000-0000-0000-000000000001','owner@example.test'),
  ('00000000-0000-0000-0000-000000000002','admin@example.test'),
  ('00000000-0000-0000-0000-000000000003','coach@example.test'),
  ('00000000-0000-0000-0000-000000000004','member@example.test'),
  ('00000000-0000-0000-0000-000000000005','other@example.test'),
  ('00000000-0000-0000-0000-000000000006','platform@example.test');
INSERT INTO public.platform_admins VALUES ('00000000-0000-0000-0000-000000000006');

SET ROLE authenticated;
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000001","email":"owner@example.test"}';
SELECT public.create_community('Alpha') AS alpha \gset
SELECT test.ok((SELECT count(*) = 1 FROM public.memberships WHERE community_id = :'alpha' AND role = 'owner'),
  'creator is owner');
SELECT test.error(format('SELECT public.leave_community(%L)', :'alpha'), '23514');
SELECT test.error(format('SELECT public.set_member_role(%L,%L,NULL)', :'alpha',
  '00000000-0000-0000-0000-000000000001'), '23514');
SELECT test.error('INSERT INTO public.platform_admins VALUES (auth.uid())', '42501');
SELECT test.error(format('INSERT INTO public.memberships VALUES (%L,auth.uid(),''owner'',now())', :'alpha'), '42501');
SELECT public.create_invitation(:'alpha', 'admin@example.test') AS admin_inv \gset
SELECT public.create_invitation(:'alpha', 'coach@example.test') AS coach_inv \gset
SELECT public.create_invitation(:'alpha', 'member@example.test') AS member_inv \gset
SELECT public.create_invitation(:'alpha') AS revoked_inv \gset
SELECT public.create_invitation(:'alpha') AS expired_inv \gset
SELECT public.revoke_invitation((:'revoked_inv'::jsonb->>'id')::uuid);
SELECT test.error('SELECT public.create_invitation(''' || :'alpha' || ''', NULL, now() - interval ''1 day'')', 'P0001');
SELECT test.error('SELECT token_hash FROM public.invitations', '42501');
RESET ROLE;
-- Simulate time passing without sleeping or changing the server clock.
UPDATE public.invitations SET created_at = now() - interval '2 days', expires_at = now() - interval '1 day'
  WHERE id = (:'expired_inv'::jsonb->>'id')::uuid;
SET ROLE authenticated;
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000005","email":"other@example.test"}';
SELECT public.create_community('Beta') AS beta \gset
SELECT test.ok((SELECT count(*) = 1 FROM public.communities), 'unrelated tenant is invisible');
SELECT test.error(format('SELECT public.join_community(%L)', :'admin_inv'::jsonb->>'token'), '42501');
SELECT test.error(format('SELECT public.join_community(%L)', :'revoked_inv'::jsonb->>'token'), 'P0001');
SELECT test.error(format('SELECT public.join_community(%L)', :'expired_inv'::jsonb->>'token'), 'P0001');
SELECT test.error(format('SELECT public.update_community(%L,''hack'',''#ffffff'',NULL)', :'alpha'), '42501');
SELECT test.error(format('SELECT public.publish_workout(%L,''hack'',''{}'')', :'alpha'), '42501');

SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000002","email":"admin@example.test"}';
SELECT public.join_community(:'admin_inv'::jsonb->>'token');
SELECT test.ok((SELECT role = 'member' FROM public.memberships WHERE community_id = :'alpha' AND user_id = auth.uid()),
  'invitations only grant member');
SELECT test.error(format('SELECT public.join_community(%L)', :'admin_inv'::jsonb->>'token'), 'P0001');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000003","email":"coach@example.test"}';
SELECT public.join_community(:'coach_inv'::jsonb->>'token');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","email":"member@example.test"}';
SELECT public.join_community(:'member_inv'::jsonb->>'token');
SELECT test.error(format('SELECT public.publish_workout(%L,''hack'',''{}'')', :'alpha'), '42501');
SELECT test.error(format('SELECT public.create_invitation(%L)', :'alpha'), '42501');
SELECT test.error(format('SELECT public.set_member_role(%L,auth.uid(),''owner'')', :'alpha'), '42501');

SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000001","email":"owner@example.test"}';
SELECT public.set_member_role(:'alpha', '00000000-0000-0000-0000-000000000002', 'admin');
SELECT public.set_member_role(:'alpha', '00000000-0000-0000-0000-000000000003', 'coach');
SELECT public.update_community(:'alpha', 'Alpha branded', '#123456', NULL);
SELECT test.error(format('SELECT public.update_community(%L,''bad'',''red'',NULL)', :'alpha'), '23514');
SELECT public.create_invitation(:'alpha', 'owner@example.test') AS owner_inv \gset
SELECT public.join_community(:'owner_inv'::jsonb->>'token');
SELECT test.ok((SELECT role = 'owner' FROM public.memberships WHERE community_id = :'alpha' AND user_id = auth.uid()),
  'joining again cannot overwrite existing role');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000002","email":"admin@example.test"}';
SELECT test.error(format('SELECT public.set_member_role(%L,auth.uid(),''owner'')', :'alpha'), '42501');
SELECT test.error(format('SELECT public.set_member_role(%L,%L,''member'')', :'alpha',
  '00000000-0000-0000-0000-000000000001'), '42501');
SELECT test.error(format('SELECT public.set_member_role(%L,%L,''admin'')', :'alpha',
  '00000000-0000-0000-0000-000000000004'), '42501');
SELECT test.error(format('SELECT public.set_member_role(%L,%L,NULL)', :'alpha',
  '00000000-0000-0000-0000-000000000001'), '42501');
SELECT public.set_member_role(:'alpha', '00000000-0000-0000-0000-000000000004', 'coach');
SELECT public.set_member_role(:'alpha', '00000000-0000-0000-0000-000000000004', 'member');

SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000003","email":"coach@example.test"}';
SELECT public.publish_workout(:'alpha', 'Today', '{"exercises":[]}') AS version1 \gset
SELECT workout_id AS workout FROM public.workout_versions WHERE id = :'version1' \gset
SELECT public.publish_workout(:'alpha', 'Tomorrow', '{"exercises":[]}', now() + interval '1 day', :'workout') AS version2 \gset
SELECT test.ok((SELECT count(*) = 2 FROM public.workout_versions), 'coach sees scheduled versions');
SELECT test.error(format('SELECT public.update_community(%L,''hack'',''#ffffff'',NULL)', :'alpha'), '42501');
SELECT test.error(format('UPDATE public.workout_versions SET title=''changed'' WHERE id=%L', :'version1'), '42501');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","email":"member@example.test"}';
SELECT test.ok((SELECT count(*) = 1 FROM public.workout_versions), 'feed excludes future publications');
SELECT test.ok((SELECT title = 'Today' FROM public.workout_versions WHERE id = :'version1'), 'past version remains visible');
SELECT test.error(format('SELECT public.publish_workout(%L,''cross tenant'',''{}'',now(),%L)', :'beta', :'workout'), '42501');
RESET ROLE;
SELECT test.error(format('UPDATE public.workout_versions SET title=''changed'' WHERE id=%L', :'version1'), '42501');
SELECT test.error(format('DELETE FROM public.workout_versions WHERE id=%L', :'version1'), '42501');
SELECT test.error('UPDATE public.audit_log SET operation=''forged''', '42501');
SELECT test.error('DELETE FROM public.audit_log', '42501');
SELECT test.ok((SELECT count(*) > 0 FROM public.audit_log WHERE table_name = 'memberships'), 'server trigger writes audit');
SELECT test.ok(NOT EXISTS (SELECT 1 FROM public.invitations
  WHERE encode(token_hash, 'hex') = :'member_inv'::jsonb->>'token'), 'tokens stored only as hashes');

SET ROLE authenticated;
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","email":"member@example.test"}';
SELECT test.error('SELECT public.mutate_training(''10000000-0000-0000-0000-000000000001'',
  ''20000000-0000-0000-0000-000000000001'',''session'',0,''{}'')', '42501');
SELECT test.error('SELECT * FROM public.pull_training()', '42501');
SELECT public.set_sync_enabled(true);
SELECT public.mutate_training('10000000-0000-0000-0000-000000000001',
  '20000000-0000-0000-0000-000000000001','session',0,
  '{"name":"Private name","notes":"Private notes","secret":"NEVER SHARE","owner_email":"private@example.test",
    "exercises":[{"name":"Squat","notes":"Exercise note","secret":"NEVER SHARE",
      "sets":[{"reps":5,"load":80,"notes":"Set note","secret":"NEVER SHARE"}]}]}') AS mutation1 \gset
SELECT test.ok(:'mutation1'::jsonb->>'status' = 'applied', 'first revision applied');
SELECT test.ok((:'mutation1'::jsonb#>>'{entity,revision}')::int = 1, 'initial revision is one');
SELECT public.mutate_training('10000000-0000-0000-0000-000000000001',
  '20000000-0000-0000-0000-000000000001','session',0,
  '{"name":"Private name","notes":"Private notes","secret":"NEVER SHARE","owner_email":"private@example.test",
    "exercises":[{"name":"Squat","notes":"Exercise note","secret":"NEVER SHARE",
      "sets":[{"reps":5,"load":80,"notes":"Set note","secret":"NEVER SHARE"}]}]}') AS retry1 \gset
SELECT test.ok(:'mutation1'::jsonb = :'retry1'::jsonb, 'identical retry returns identical receipt');
SELECT test.ok((SELECT count(*) = 1 FROM public.training_changes), 'retry emits no extra event');
SELECT test.error('SELECT public.mutate_training(''10000000-0000-0000-0000-000000000001'',
  ''20000000-0000-0000-0000-000000000001'',''session'',0,''{"different":true}'')', 'P0001');
SELECT public.mutate_training('10000000-0000-0000-0000-000000000002',
  '20000000-0000-0000-0000-000000000001','session',0,'{"notes":"offline competitor"}') AS conflict \gset
SELECT test.ok(:'conflict'::jsonb->>'status' = 'conflict', 'stale revision conflicts, never clock LWW');
SELECT test.ok((SELECT server_snapshot->'payload'->>'name' = 'Private name' AND
  submitted_snapshot->'payload'->>'notes' = 'offline competitor' FROM public.training_conflicts),
  'both conflict candidates retained');
SELECT test.ok((SELECT revision = 1 FROM public.training_entities), 'conflict does not overwrite winner');
SELECT test.ok((SELECT count(*) = 2 FROM public.pull_training(0, 200)), 'cursor includes conflict event');
SELECT test.ok((SELECT sequence = 2 AND event_kind = 'conflict' FROM public.pull_training(1, 1)),
  'pagination resumes strictly after cursor');
SELECT test.error('SELECT * FROM public.pull_training(-1,200)', 'P0001');
SELECT test.error('SELECT * FROM public.pull_training(0,1001)', 'P0001');
SELECT test.error('UPDATE public.training_entities SET revision=100', '42501');
SELECT test.error('INSERT INTO public.audit_log(table_name,operation) VALUES (''fake'',''INSERT'')', '42501');

-- Explicit snapshots: each privacy control is independent and unknown fields
-- are excluded even when every privacy control is enabled.
SELECT public.create_public_snapshot('20000000-0000-0000-0000-000000000001', now() + interval '1 hour')
  AS share_default \gset
SELECT public.create_public_snapshot('20000000-0000-0000-0000-000000000001', now() + interval '1 hour', true, false, false)
  AS share_names \gset
SELECT public.create_public_snapshot('20000000-0000-0000-0000-000000000001', now() + interval '1 hour', false, true, false)
  AS share_load \gset
SELECT public.create_public_snapshot('20000000-0000-0000-0000-000000000001', now() + interval '1 hour', false, false, true)
  AS share_notes \gset
SELECT public.create_public_snapshot('20000000-0000-0000-0000-000000000001', now() + interval '1 hour', true, true, true)
  AS share_all \gset
SELECT test.error('SELECT public.create_public_snapshot(''20000000-0000-0000-0000-000000000001'',now())','P0001');
SELECT public.mutate_training('10000000-0000-0000-0000-000000000003',
  '20000000-0000-0000-0000-000000000001','session',1,'{"name":"edited"}') AS mutation2 \gset
SELECT test.ok((:'mutation2'::jsonb#>>'{entity,revision}')::int = 2, 'explicit conflict resolution increments revision');
SELECT public.mutate_training('10000000-0000-0000-0000-000000000004',
  '20000000-0000-0000-0000-000000000001','session',2,'{}',true) AS deletion \gset
SELECT test.ok((SELECT revision = 3 AND deleted_at IS NOT NULL AND payload = '{}'::jsonb
  FROM public.training_entities), 'delete retains revisioned tombstone');
SELECT test.ok((SELECT sequence = 4 AND event_kind = 'delete' FROM public.pull_training(3)),
  'incremental cursor receives deletion');
SELECT test.error('SELECT public.create_public_snapshot(''20000000-0000-0000-0000-000000000001'',
  now() + interval ''1 day'')','P0001');
SELECT public.set_sync_enabled(false);
SELECT test.error('SELECT * FROM public.pull_training()', '42501');
SELECT test.error('SELECT public.mutate_training(''10000000-0000-0000-0000-000000000005'',
  ''20000000-0000-0000-0000-000000000001'',''session'',3,''{}'')', '42501');
SELECT public.set_sync_enabled(true);
SELECT test.ok((SELECT count(*) = 4 FROM public.pull_training()), 're-enabling retains history');

SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000003","email":"coach@example.test"}';
SELECT test.ok((SELECT count(*) = 0 FROM public.training_entities), 'coach cannot read private training');
SELECT test.ok((SELECT count(*) = 0 FROM public.training_conflicts), 'coach cannot read private conflicts');
SELECT test.ok((SELECT count(*) = 0 FROM public.training_changes), 'coach cannot read private events');
SELECT test.ok((SELECT count(*) = 0 FROM public.mutation_receipts), 'coach cannot read private receipts');
SELECT test.ok((SELECT count(*) = 0 FROM public.public_snapshots), 'coach cannot enumerate shares');
SELECT test.error('SELECT public.create_public_snapshot(''20000000-0000-0000-0000-000000000001'',
  now() + interval ''1 day'')','P0001');
SELECT public.revoke_public_snapshot((:'share_all'::jsonb->>'id')::uuid);
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000006","email":"platform@example.test"}';
SELECT test.ok((SELECT count(*) = 2 FROM public.communities), 'platform role can see communities');
SELECT test.ok((SELECT count(*) = 0 FROM public.training_entities), 'even platform admin cannot read private training');
SELECT test.ok((SELECT count(*) = 0 FROM public.audit_log WHERE table_name = 'training_entities'),
  'platform admin cannot read another users private audit');
SELECT test.error('INSERT INTO public.platform_admins VALUES (auth.uid())', '42501');

SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000005","email":"other@example.test"}';
SELECT public.set_sync_enabled(true);
SELECT public.mutate_training('10000000-0000-0000-0000-000000000001',
  '20000000-0000-0000-0000-000000000001','session',0,'{"name":"Different account"}') AS other_mutation \gset
SELECT test.ok((:'other_mutation'::jsonb#>>'{entity,revision}')::int = 1,
  'entity IDs and mutation IDs are scoped to the signed-in account');
SELECT test.ok((SELECT count(*) = 1 AND min(sequence) = 1 FROM public.pull_training()),
  'different account has an independent cursor stream');
SELECT test.ok((SELECT count(*) = 1 AND min(payload->>'name') = 'Different account'
  FROM public.training_entities), 'different account sees only its private entity');
SELECT test.error(format('SELECT public.publish_workout(%L,''foreign workout'',''{}'',now(),%L)', :'beta', :'workout'),
  'P0001');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","email":"member@example.test"}';
SELECT test.ok((SELECT revision = 3 AND deleted_at IS NOT NULL FROM public.training_entities),
  'same ID in a different account cannot overwrite this account');

SET ROLE anon;
SET request.jwt.claims = '{}';
SELECT test.error('SELECT * FROM public.communities', '42501');
SELECT test.error('SELECT * FROM public.public_snapshots', '42501');
SELECT test.error('SELECT public.create_community(''anonymous'')', '42501');
SELECT public.get_public_snapshot(:'share_default'::jsonb->>'token') AS default_payload \gset
SELECT test.ok(:'default_payload'::jsonb = '{"schema_version":1,"exercises":[{"sets":[{"reps":5}]}]}'::jsonb,
  'default share excludes all identifying names, loads and notes');
SELECT test.ok(public.get_public_snapshot(:'share_names'::jsonb->>'token') =
  '{"schema_version":1,"name":"Private name","exercises":[{"name":"Squat","sets":[{"reps":5}]}]}'::jsonb,
  'name control independent');
SELECT test.ok(public.get_public_snapshot(:'share_load'::jsonb->>'token') =
  '{"schema_version":1,"exercises":[{"sets":[{"reps":5,"load":80}]}]}'::jsonb,
  'load control independent');
SELECT test.ok(public.get_public_snapshot(:'share_notes'::jsonb->>'token') =
  '{"schema_version":1,"notes":"Private notes","exercises":[{"notes":"Exercise note","sets":[{"reps":5,"notes":"Set note"}]}]}'::jsonb,
  'notes control independent');
SELECT test.ok(public.get_public_snapshot(:'share_all'::jsonb->>'token')::text NOT LIKE '%NEVER SHARE%'
  AND public.get_public_snapshot(:'share_all'::jsonb->>'token')::text NOT LIKE '%owner_email%',
  'allowlist excludes unknown private fields');
SELECT test.ok(public.get_public_snapshot(:'share_all'::jsonb->>'token')->>'name' = 'Private name',
  'snapshot survives source edits and deletion, and foreign revocation is a no-op');
SELECT test.ok(public.get_public_snapshot(repeat('0',64)) IS NULL, 'unknown token reveals nothing');
SELECT test.error('SELECT public.sanitize_snapshot(''{}'',true,true,true)', '42501');
RESET ROLE;
UPDATE public.public_snapshots SET expires_at = now() - interval '1 second'
  WHERE id = (:'share_names'::jsonb->>'id')::uuid;
SET ROLE anon;
SELECT test.ok(public.get_public_snapshot(:'share_names'::jsonb->>'token') IS NULL, 'expired snapshot unavailable');
SET ROLE authenticated;
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","email":"member@example.test"}';
SELECT public.revoke_public_snapshot((:'share_all'::jsonb->>'id')::uuid);
SET ROLE anon;
SELECT test.ok(public.get_public_snapshot(:'share_all'::jsonb->>'token') IS NULL, 'revoked snapshot unavailable');
RESET ROLE;
SELECT test.error('UPDATE public.training_conflicts SET submitted_snapshot=''{}''', '42501');
SELECT test.error('DELETE FROM public.training_changes', '42501');
SELECT test.error('UPDATE public.mutation_receipts SET result=''{}''', '42501');

-- Storage transport constraints, validation gate and tenant-scoped reads.
SELECT test.ok((SELECT NOT public AND file_size_limit = 2097152 AND
  NOT ('image/svg+xml' = ANY(allowed_mime_types)) FROM storage.buckets WHERE id = 'community-logos'),
  'logo bucket private, bounded and raster-only');
INSERT INTO storage.objects(bucket_id,name,metadata) VALUES
  ('community-logos', :'alpha' || '/30000000-0000-0000-0000-000000000001.png','{"server_validated":true}'),
  ('community-logos', :'alpha' || '/30000000-0000-0000-0000-000000000002.png','{}'),
  ('community-logos', :'beta' || '/30000000-0000-0000-0000-000000000003.png','{"server_validated":true}');
SET ROLE authenticated;
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000001","email":"owner@example.test"}';
SELECT test.error(format('SELECT public.update_community(%L,''Alpha'',''#123456'',%L)',
  :'alpha', :'alpha' || '/30000000-0000-0000-0000-000000000002.png'), 'P0001');
SELECT test.error(format('SELECT public.update_community(%L,''Alpha'',''#123456'',%L)',
  :'alpha', :'beta' || '/30000000-0000-0000-0000-000000000003.png'), '23514');
SELECT public.update_community(:'alpha','Alpha','#123456',
  :'alpha' || '/30000000-0000-0000-0000-000000000001.png');
SELECT test.ok((SELECT count(*) = 1 FROM storage.objects), 'only attached own-tenant logos visible');
SELECT test.error(format('INSERT INTO storage.objects(bucket_id,name,metadata)
  VALUES (''community-logos'',%L,''{"server_validated":true}'')',
  :'alpha' || '/30000000-0000-0000-0000-000000000004.png'), '42501');
WITH changed AS (UPDATE storage.objects SET metadata='{"server_validated":true}' RETURNING *)
  SELECT test.ok(count(*) = 0, 'cannot forge logo validation metadata') FROM changed;
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000005","email":"other@example.test"}';
SELECT test.ok((SELECT count(*) = 0 FROM storage.objects), 'other tenant cannot read alpha logo');
SET ROLE anon;
SELECT test.ok((SELECT count(*) = 0 FROM storage.objects), 'anonymous cannot enumerate logos');
RESET ROLE;

-- Hand ownership over, then preserve the new last owner.
SET ROLE authenticated;
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000001","email":"owner@example.test"}';
SELECT public.set_member_role(:'alpha','00000000-0000-0000-0000-000000000002','owner');
SELECT public.set_member_role(:'alpha','00000000-0000-0000-0000-000000000001','member');
SELECT test.error(format('SELECT public.set_member_role(%L,auth.uid(),''owner'')', :'alpha'), '42501');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000002","email":"admin@example.test"}';
SELECT test.error(format('SELECT public.leave_community(%L)', :'alpha'), '23514');
RESET ROLE;
SELECT 'ALL BACKEND SQL ASSERTIONS PASSED' AS result;
