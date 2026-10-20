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
CREATE FUNCTION test.workout(title text) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT jsonb_build_object('schemaVersion',1,'id','workout-a','title',title,'scoring','none',
    'movements',jsonb_build_array(jsonb_build_object('id','movement-a','source','user',
      'labels',jsonb_build_object('en','Squat'),'category','strength','defaultUnit','reps',
      'trackedMetrics',jsonb_build_array('reps','loadGrams'),'loadType','external','bodyweight',false)),
    'sections',jsonb_build_array(jsonb_build_object('id','section-a','title','Work','format','free',
      'prescriptions',jsonb_build_array(jsonb_build_object('id','prescription-a',
        'movementId','movement-a','reps',5,'loadGrams',1000)))));
$$;
GRANT EXECUTE ON FUNCTION test.workout(text) TO authenticated;
CREATE FUNCTION test.result(title text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE w jsonb := test.workout(title) || '{"notes":"Private notes","secret":"NEVER SHARE"}'::jsonb;
BEGIN
  RETURN jsonb_build_object('schemaVersion',1,'id','result-a','workout',w,
    'sets',jsonb_build_array(jsonb_build_object('id','set-a','sectionId','section-a',
      'prescriptionId','prescription-a','movementId','movement-a','reps',5,'loadGrams',80000,
      'durationMs',30000,'distanceMm',1000,'calories',12,'completed',true,'successful',true,
      'omitted',false,'secret','NEVER SHARE')),
    'score',jsonb_build_object('reps',5,'loadGrams',80000),'finished',true,'recordedAtMs',42,
    'classificationOverride',jsonb_build_object('value','custom','source','manual','reason','NEVER SHARE'),
    'frozenFingerprint',public.workout_fingerprint(w)::text,'secret','NEVER SHARE',
    'owner_email','private@example.test');
END $$;
GRANT EXECUTE ON FUNCTION test.result(text) TO authenticated;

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
SELECT public.save_workout_draft(:'alpha', 'Today',
  test.workout('Today') || '{"incomplete":true}'::jsonb) AS draft1 \gset
SELECT test.ok((:'draft1'::jsonb->>'revision')::int = 1, 'first draft revision');
SELECT test.ok((SELECT content->'incomplete' = 'true'::jsonb FROM public.workout_drafts),
  'incomplete workouts can be saved as drafts');
SELECT test.error(format('SELECT public.publish_workout(%L,''Today'',%L,now(),%L)',
  :'alpha', test.workout('Today') || '{"incomplete":true}'::jsonb, :'draft1'::jsonb->>'workout_id'), 'P0001');
SELECT public.save_workout_draft(:'alpha', 'Today', test.workout('Today'),
  (:'draft1'::jsonb->>'workout_id')::uuid, 1) AS draft2 \gset
SELECT test.ok((:'draft2'::jsonb->>'revision')::int = 2, 'draft edit revision advances');
SELECT test.error(format('SELECT public.save_workout_draft(%L,''Today'',%L,%L,1)',
  :'alpha', test.workout('Today'), :'draft1'::jsonb->>'workout_id'), '40001');
SELECT test.ok((SELECT revision = 2 FROM public.workout_drafts), 'stale draft does not overwrite');
SELECT public.publish_workout(:'alpha', 'Today', test.workout('Today'), now(),
  (:'draft1'::jsonb->>'workout_id')::uuid, 2) AS version1 \gset
SELECT workout_id AS workout FROM public.workout_versions WHERE id = :'version1' \gset
SELECT public.save_workout_draft(:'alpha', 'Edited draft', test.workout('Edited draft'), :'workout', 2);
SELECT test.ok((SELECT title = 'Today' FROM public.workout_versions WHERE id = :'version1'),
  'draft edits never change published snapshot');
SELECT test.error(format('SELECT public.publish_workout(%L,''Today'',%L,now(),%L)',
  :'alpha', test.workout('Today'), :'workout'), '40001');
SELECT public.save_workout_draft(:'alpha', 'Tomorrow', test.workout('Tomorrow'), :'workout', 3);
SELECT test.error(format('SELECT public.publish_workout(%L,''Tomorrow'',%L,now(),%L,3)',
  :'alpha', test.workout('Tomorrow'), :'workout'), '40001');
SELECT test.error(format('SELECT public.publish_workout(%L,''Edited draft'',%L,now(),%L,3)',
  :'alpha', test.workout('Edited draft'), :'workout'), '40001');
SELECT test.error(format('SELECT public.publish_workout(%L,''Edited draft'',%L,now(),%L,4)',
  :'alpha', test.workout('Edited draft'), :'workout'), '40001');
SELECT test.error(format('SELECT public.publish_workout(%L,''Tomorrow'',%L,now(),%L)',
  :'alpha', test.workout('Tomorrow'), :'workout'), '40001');
SELECT test.ok((SELECT count(*) = 1 FROM public.workout_versions), 'stale or missing draft revision emits no publication');
SELECT test.ok((SELECT revision = 4 AND title = 'Tomorrow' FROM public.workout_drafts), 'failed publish preserves newer saved draft');
SELECT public.publish_workout(:'alpha', 'Tomorrow', test.workout('Tomorrow'), now() + interval '1 day', :'workout', 4) AS version2 \gset
SELECT test.ok((SELECT count(*) = 2 FROM public.workout_versions), 'coach sees scheduled versions');
SELECT test.error(format('SELECT public.publish_workout(%L,''invalid'',''{}'')', :'alpha'), 'P0001');
SELECT test.error(format('SELECT public.publish_workout(%L,''different title'',%L)', :'alpha',
  test.workout('Content title')), 'P0001');
SELECT test.error('SELECT public.validate_workout_content(test.workout(''Private helper''))', '42501');
SELECT test.error(format('SELECT public.update_community(%L,''hack'',''#ffffff'',NULL)', :'alpha'), '42501');
SELECT test.error(format('UPDATE public.workout_versions SET title=''changed'' WHERE id=%L', :'version1'), '42501');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","email":"member@example.test"}';
SELECT test.ok((SELECT count(*) = 1 FROM public.workout_versions), 'feed excludes future publications');
SELECT test.ok((SELECT count(*) = 0 FROM public.workout_drafts), 'members cannot read unpublished drafts');
SELECT test.error(format('SELECT public.save_workout_draft(%L,''hack'',%L)', :'alpha', test.workout('hack')), '42501');
SELECT test.error(format('SELECT public.archive_workout(%L,%L)', :'alpha', :'workout'), '42501');
SELECT test.ok((SELECT title = 'Today' FROM public.workout_versions WHERE id = :'version1'), 'past version remains visible');
SELECT test.error(format('SELECT public.publish_workout(%L,''cross tenant'',''{}'',now(),%L)', :'beta', :'workout'), '42501');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000003","email":"coach@example.test"}';
SELECT public.archive_workout(:'alpha', :'workout');
SELECT test.ok((SELECT count(*) = 2 FROM public.workout_versions), 'archive preserves all immutable versions for publishers');
SELECT test.error(format('SELECT public.publish_workout(%L,''Today'',%L,now(),%L)',
  :'alpha', test.workout('Today'), :'workout'), 'P0001');
SELECT test.error(format('SELECT public.save_workout_draft(%L,''Today'',%L,%L,4)',
  :'alpha', test.workout('Today'), :'workout'), 'P0001');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","email":"member@example.test"}';
SELECT test.ok((SELECT count(*) = 0 FROM public.workout_versions), 'archive removes versions from member feed');
SELECT test.ok((SELECT count(*) = 0 FROM public.workouts), 'archived logical workout hidden from members');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000003","email":"coach@example.test"}';
SELECT public.archive_workout(:'alpha', :'workout', false);
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","email":"member@example.test"}';
SELECT test.ok((SELECT count(*) = 1 FROM public.workout_versions), 'unarchive restores eligible feed entries');
RESET ROLE;
SELECT test.error(format('UPDATE public.workout_versions SET title=''changed'' WHERE id=%L', :'version1'), '42501');
SELECT test.error(format('DELETE FROM public.workout_versions WHERE id=%L', :'version1'), '42501');
SELECT test.error('UPDATE public.audit_log SET operation=''forged''', '42501');
SELECT test.error('DELETE FROM public.audit_log', '42501');
SELECT test.ok((SELECT count(*) > 0 FROM public.audit_log WHERE table_name = 'memberships'), 'server trigger writes audit');
SELECT test.ok(NOT EXISTS (SELECT 1 FROM public.invitations
  WHERE encode(token_hash, 'hex') = :'member_inv'::jsonb->>'token'), 'tokens stored only as hashes');

-- Publication validation matches shared Dart model invariants, not just JSON
-- shape. Unknown optional fields are retained but never grant capabilities.
SELECT public.validate_workout_content(test.workout('Valid default'));
SELECT test.error('SELECT public.validate_workout_content(''{}'')', 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{schemaVersion}','2')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{sections,0,format}','"amrap"')), 'P0001');
SELECT public.validate_workout_content(jsonb_set(jsonb_set(jsonb_set(test.workout('Valid AMRAP'),
  '{sections,0,format}','"amrap"'),'{sections,0,durationMs}','60000'),'{scoring}','"roundsReps"'));
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(jsonb_set(jsonb_set(test.workout('x'),'{sections,0,format}','"amrap"'),
    '{sections,0,durationMs}','60000'),'{scoring}','"time"')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(jsonb_set(test.workout('x'),'{sections,0,format}','"amrap"'),
    '{sections,0,durationMs}','0')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{sections,0,prescriptions,0,reps}','1.5')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{sections,0,prescriptions,0,reps}','1.0')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{title}',to_jsonb(E'\t\n'::text))), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{sections,0,prescriptions,0,loadGrams}','-1')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{sections,0,prescriptions,0,movementId}','"unknown"')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{movements,0,source}','"unknown"')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{movements,0,labels}','{"en":""}')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{movements,0,trackedMetrics}','["reps","reps"]')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{movements,0,defaultUnit}','"ounces"')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{parentId}','"workout-a"')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{tags}','["strength","strength"]')), 'P0001');
SELECT test.error(format('SELECT public.validate_workout_content(%L)',
  jsonb_set(test.workout('x'),'{sections,0,prescriptions}',
    (test.workout('x')#>'{sections,0,prescriptions}') || (test.workout('x')#>'{sections,0,prescriptions}'))), 'P0001');
DO $$
DECLARE w jsonb; f text; score text; formats text[] := ARRAY['strength','forTime','amrap','emom','intervals',
  'tabata','chipper','maxEffort','cardio','notes','free'];
BEGIN
  FOREACH f IN ARRAY formats LOOP
    w := jsonb_set(test.workout('Every format'),'{sections,0,format}',to_jsonb(f));
    IF f = 'amrap' THEN w := jsonb_set(w,'{sections,0,durationMs}','60000'); END IF;
    IF f IN ('emom','intervals','tabata') THEN
      w := jsonb_set(jsonb_set(w,'{sections,0,rounds}','8'),'{sections,0,workMs}','20000');
      IF f <> 'emom' THEN
        PERFORM test.error(format('SELECT public.validate_workout_content(%L)', w), 'P0001');
        w := jsonb_set(w,'{sections,0,restMs}','0');
      END IF;
    END IF;
    IF f = 'notes' THEN w := jsonb_set(w,'{sections,0,prescriptions}','[]'); END IF;
    PERFORM public.validate_workout_content(w);
    FOREACH score IN ARRAY ARRAY['none','time','roundsReps','load','reps','distance','calories','passFail'] LOOP
      w := jsonb_set(w,'{scoring}',to_jsonb(score));
      IF score = 'none' OR f = 'free' OR (CASE f
        WHEN 'strength' THEN score IN ('load','reps','passFail')
        WHEN 'forTime' THEN score IN ('time','passFail')
        WHEN 'chipper' THEN score IN ('time','passFail')
        WHEN 'amrap' THEN score IN ('roundsReps','reps','distance','calories')
        WHEN 'emom' THEN score IN ('reps','load','passFail')
        WHEN 'intervals' THEN score IN ('time','reps','distance','calories','passFail')
        WHEN 'tabata' THEN score IN ('time','reps','distance','calories','passFail')
        WHEN 'maxEffort' THEN score IN ('load','reps','distance','calories','time')
        WHEN 'cardio' THEN score IN ('time','distance','calories')
        ELSE false END) THEN
        PERFORM public.validate_workout_content(w);
      ELSE
        PERFORM test.error(format('SELECT public.validate_workout_content(%L)', w), 'P0001');
      END IF;
    END LOOP;
  END LOOP;
END $$;

SELECT public.validate_result_content(test.result('Canonical result'));
SELECT test.ok(public.workout_fingerprint(test.workout('x')) =
  '{"version":1,"benchmarkKey":null,"scoring":"none","sections":[{"format":"free","rounds":null,"durationMs":null,"workMs":null,"restMs":null,"timeCapMs":null,"prescriptions":[{"movementId":"movement-a","bodyweight":false,"loadType":"external","reps":5,"loadGrams":1000,"durationMs":null,"distanceMm":null,"calories":null}]}]}',
  'fingerprint uses the exact shared Dart JSON key order and compact encoding');
SELECT test.error(format('SELECT public.validate_result_content(%L)',
  jsonb_set(test.result('x'),'{frozenFingerprint}',
    to_jsonb(((test.result('x')->>'frozenFingerprint')::jsonb)::text))), 'P0001');
SELECT test.error(format('SELECT public.validate_result_content(%L)',
  jsonb_set(test.result('x'),'{sets,0,loadGrams}','-1')), 'P0001');
SELECT test.error(format('SELECT public.validate_result_content(%L)',
  jsonb_set(test.result('x'),'{sets,0,durationMs}','1.5')), 'P0001');
SELECT test.error(format('SELECT public.validate_result_content(%L)',
  jsonb_set(test.result('x'),'{sets,0,omitted}','true')), 'P0001');
SELECT test.error(format('SELECT public.validate_result_content(%L)',
  jsonb_set(test.result('x'),'{sets,0,completed}','false')), 'P0001');
SELECT test.error(format('SELECT public.validate_result_content(%L)',
  jsonb_set(test.result('x'),'{sets,0,movementId}','"missing"')), 'P0001');
SELECT test.error(format('SELECT public.validate_result_content(%L)',
  jsonb_set(test.result('x'),'{sets,0,sectionId}','"missing"')), 'P0001');
SELECT test.error(format('SELECT public.validate_result_content(%L)',
  jsonb_set(test.result('x'),'{sets,0,prescriptionId}','"missing"')), 'P0001');
SELECT test.error(format('SELECT public.validate_result_content(%L)',
  jsonb_set(test.result('x'),'{classificationOverride,source}','"automatic"')), 'P0001');
SELECT test.error(format('SELECT public.validate_result_content(%L)',
  jsonb_set(test.result('x'),'{frozenFingerprint}','"{}"')), 'P0001');
DO $$
DECLARE r jsonb := test.result('Time result');
BEGIN
  r := jsonb_set(r,'{workout,scoring}','"time"');
  r := jsonb_set(r,'{frozenFingerprint}',to_jsonb(public.workout_fingerprint(r->'workout')::text));
  PERFORM test.error(format('SELECT public.validate_result_content(%L)', r), 'P0001');
  r := jsonb_set(r,'{score,timeMs}','30000');
  PERFORM public.validate_result_content(r);
  r := jsonb_set(r,'{score,timeMs}','0');
  PERFORM test.error(format('SELECT public.validate_result_content(%L)', r), 'P0001');
END $$;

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
SELECT test.error('SELECT public.create_public_snapshot(''20000000-0000-0000-0000-000000000001'',
  now() + interval ''1 day'')', 'P0001');
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000001","email":"owner@example.test"}';
SELECT public.set_sync_enabled(true);
SELECT public.mutate_training('10000000-0000-0000-0000-000000000001',
  '20000000-0000-0000-0000-000000000001','result',0,test.result('Private name'));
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
SELECT public.mutate_training('10000000-0000-0000-0000-000000000002',
  '20000000-0000-0000-0000-000000000001','result',1,test.result('Edited source'));
SELECT public.mutate_training('10000000-0000-0000-0000-000000000003',
  '20000000-0000-0000-0000-000000000001','result',2,'{}',true);
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000004","email":"member@example.test"}';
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
SELECT public.mutate_training('10000000-0000-0000-0000-000000000002',
  '20000000-0000-0000-0000-000000000002','movement',0,test.workout('Movement')#>'{movements,0}');
SELECT public.mutate_training('10000000-0000-0000-0000-000000000003',
  '20000000-0000-0000-0000-000000000003','workout',0,test.workout('Canonical workout'));
SELECT public.mutate_training('10000000-0000-0000-0000-000000000004',
  '20000000-0000-0000-0000-000000000004','profile',0,'{"locale":"en","weightUnit":"kg"}');
SELECT test.error('SELECT public.mutate_training(''10000000-0000-0000-0000-000000000005'',
  ''20000000-0000-0000-0000-000000000005'',''routine'',0,''{}'')', 'P0001');
SELECT test.error('SELECT public.mutate_training(''10000000-0000-0000-0000-000000000006'',
  ''20000000-0000-0000-0000-000000000006'',''result'',0,''{}'')', 'P0001');
SELECT test.error('SELECT public.mutate_training(''10000000-0000-0000-0000-000000000007'',
  ''20000000-0000-0000-0000-000000000007'',''workout'',0,''{}'')', 'P0001');
SELECT test.ok((SELECT count(*) = 4 FROM public.training_entities), 'canonical kinds accepted; invalid payloads create no entity');
SELECT test.error(format('SELECT public.publish_workout(%L,''foreign workout'',%L,now(),%L)',
  :'beta', test.workout('foreign workout'), :'workout'),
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
SELECT test.ok(:'default_payload'::jsonb =
  '{"schemaVersion":1,"workout":{"scoring":"none"},"sets":[{"reps":5,"durationMs":30000,"distanceMm":1000,
    "calories":12,"completed":true,"successful":true,"omitted":false}],"score":{"reps":5},"finished":true}'::jsonb,
  'default share excludes all identifying names, loads and notes');
SELECT test.ok(public.get_public_snapshot(:'share_names'::jsonb->>'token') =
  jsonb_set(jsonb_set(:'default_payload'::jsonb,'{workout,title}','"Private name"'),
    '{sets,0,movementLabels}','{"en":"Squat"}'),
  'name control independent');
SELECT test.ok(public.get_public_snapshot(:'share_load'::jsonb->>'token') =
  jsonb_set(jsonb_set(:'default_payload'::jsonb,'{sets,0,loadGrams}','80000'),'{score,loadGrams}','80000'),
  'load control independent');
SELECT test.ok(public.get_public_snapshot(:'share_notes'::jsonb->>'token') =
  jsonb_set(:'default_payload'::jsonb,'{workout,notes}','"Private notes"'),
  'notes control independent');
SELECT test.ok(public.get_public_snapshot(:'share_all'::jsonb->>'token')::text NOT LIKE '%NEVER SHARE%'
  AND public.get_public_snapshot(:'share_all'::jsonb->>'token')::text NOT LIKE '%owner_email%',
  'allowlist excludes unknown private fields');
SELECT test.ok(public.get_public_snapshot(:'share_all'::jsonb->>'token')#>>'{workout,title}' = 'Private name',
  'snapshot survives source edits and deletion, and foreign revocation is a no-op');
SELECT test.ok(NOT (public.get_public_snapshot(:'share_all'::jsonb->>'token') ?| ARRAY[
  'id','recordedAtMs','frozenFingerprint','classificationOverride']), 'private identity/fingerprint fields never shared');
SELECT test.ok(public.get_public_snapshot(repeat('0',64)) IS NULL, 'unknown token reveals nothing');
SELECT test.error('SELECT public.sanitize_snapshot(''{}'',true,true,true)', '42501');
RESET ROLE;
UPDATE public.public_snapshots SET expires_at = now() - interval '1 second'
  WHERE id = (:'share_names'::jsonb->>'id')::uuid;
SET ROLE anon;
SELECT test.ok(public.get_public_snapshot(:'share_names'::jsonb->>'token') IS NULL, 'expired snapshot unavailable');
SET ROLE authenticated;
SET request.jwt.claims = '{"sub":"00000000-0000-0000-0000-000000000001","email":"owner@example.test"}';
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
