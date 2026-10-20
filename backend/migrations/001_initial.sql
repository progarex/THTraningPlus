-- Apply as the database owner to a fresh Supabase project.
-- auth.uid()/auth.jwt() must come from Supabase's trusted JWT gateway, never
-- from a direct database login allowed to set arbitrary request.jwt.claims.
BEGIN;

CREATE SCHEMA IF NOT EXISTS extensions;
CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA extensions;
REVOKE CREATE ON SCHEMA public FROM PUBLIC, anon, authenticated;
GRANT USAGE ON SCHEMA public TO anon, authenticated;

CREATE TYPE public.community_role AS ENUM ('owner', 'admin', 'coach', 'member');

CREATE TABLE public.platform_admins (
  user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE
);
-- Provision platform_admins only through trusted SQL/service administration.
CREATE TABLE public.communities (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name text NOT NULL CHECK (length(name) BETWEEN 1 AND 120),
  accent_color text NOT NULL DEFAULT '#2563eb' CHECK (accent_color ~ '^#[0-9a-fA-F]{6}$'),
  logo_path text,
  membership_revision bigint NOT NULL DEFAULT 0 CHECK (membership_revision >= 0),
  created_by uuid NOT NULL REFERENCES auth.users(id),
  created_at timestamptz NOT NULL DEFAULT now(),
  CHECK (logo_path IS NULL OR logo_path ~
    ('^' || id::text || '/[0-9a-f-]{36}\.(png|jpg|jpeg|webp)$'))
);
CREATE TABLE public.memberships (
  community_id uuid NOT NULL REFERENCES public.communities(id),
  user_id uuid NOT NULL REFERENCES auth.users(id),
  role public.community_role NOT NULL DEFAULT 'member',
  joined_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (community_id, user_id)
);
CREATE INDEX memberships_user_idx ON public.memberships(user_id, community_id);
CREATE TABLE public.invitations (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  community_id uuid NOT NULL REFERENCES public.communities(id),
  token_hash bytea NOT NULL UNIQUE,
  email text,
  created_by uuid NOT NULL REFERENCES auth.users(id),
  created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL,
  revoked_at timestamptz,
  accepted_by uuid REFERENCES auth.users(id),
  accepted_at timestamptz,
  CHECK (expires_at > created_at)
);

CREATE TABLE public.workouts (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  community_id uuid NOT NULL REFERENCES public.communities(id),
  created_by uuid NOT NULL REFERENCES auth.users(id),
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (id, community_id)
);
CREATE TABLE public.workout_versions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  workout_id uuid NOT NULL,
  community_id uuid NOT NULL,
  version integer NOT NULL CHECK (version > 0),
  title text NOT NULL CHECK (length(title) BETWEEN 1 AND 200),
  content jsonb NOT NULL CHECK (jsonb_typeof(content) = 'object' AND octet_length(content::text) <= 262144),
  published_by uuid NOT NULL REFERENCES auth.users(id),
  published_at timestamptz NOT NULL DEFAULT now(),
  available_at timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (workout_id, community_id) REFERENCES public.workouts(id, community_id),
  UNIQUE (workout_id, version)
);
CREATE INDEX workout_feed_idx ON public.workout_versions(community_id, available_at, id);

CREATE TABLE public.sync_settings (
  user_id uuid PRIMARY KEY REFERENCES auth.users(id),
  enabled boolean NOT NULL DEFAULT false,
  head_sequence bigint NOT NULL DEFAULT 0 CHECK (head_sequence >= 0)
);
CREATE TABLE public.training_entities (
  user_id uuid NOT NULL REFERENCES auth.users(id),
  id uuid NOT NULL,
  kind text NOT NULL CHECK (kind IN ('session', 'exercise', 'routine', 'body_metric')),
  revision bigint NOT NULL CHECK (revision > 0),
  server_sequence bigint NOT NULL CHECK (server_sequence > 0),
  payload jsonb NOT NULL CHECK (jsonb_typeof(payload) = 'object' AND octet_length(payload::text) <= 262144),
  deleted_at timestamptz,
  updated_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, id)
);
CREATE TABLE public.training_conflicts (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id),
  entity_id uuid NOT NULL,
  expected_revision bigint NOT NULL,
  server_snapshot jsonb,
  submitted_snapshot jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE public.training_changes (
  user_id uuid NOT NULL REFERENCES auth.users(id),
  sequence bigint NOT NULL CHECK (sequence > 0),
  entity_id uuid NOT NULL,
  revision bigint NOT NULL,
  event_kind text NOT NULL CHECK (event_kind IN ('upsert', 'delete', 'conflict')),
  snapshot jsonb,
  conflict_id uuid REFERENCES public.training_conflicts(id),
  PRIMARY KEY (user_id, sequence)
);
CREATE TABLE public.mutation_receipts (
  user_id uuid NOT NULL REFERENCES auth.users(id),
  mutation_id uuid NOT NULL,
  request_hash bytea NOT NULL,
  result jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, mutation_id)
);
CREATE TABLE public.public_snapshots (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id),
  token_hash bytea NOT NULL UNIQUE,
  payload jsonb NOT NULL,
  include_name boolean NOT NULL,
  include_load boolean NOT NULL,
  include_notes boolean NOT NULL,
  expires_at timestamptz NOT NULL,
  revoked_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE public.audit_log (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  actor_id uuid,
  community_id uuid,
  table_name text NOT NULL,
  operation text NOT NULL,
  record_id text,
  occurred_at timestamptz NOT NULL DEFAULT now()
);

CREATE FUNCTION public.current_user_id() RETURNS uuid
LANGUAGE plpgsql STABLE SET search_path = '' AS $$
DECLARE u uuid := auth.uid();
BEGIN
  IF u IS NULL THEN RAISE EXCEPTION 'authentication required' USING ERRCODE = '42501'; END IF;
  RETURN u;
END $$;
CREATE FUNCTION public.is_platform_admin() RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT auth.uid() IS NOT NULL AND EXISTS (
    SELECT 1 FROM public.platform_admins WHERE user_id = auth.uid()
  );
$$;
CREATE FUNCTION public.has_community_role(c uuid, roles public.community_role[]) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT auth.uid() IS NOT NULL AND EXISTS (
    SELECT 1 FROM public.memberships
    WHERE community_id = c AND user_id = auth.uid() AND role = ANY(roles)
  );
$$;
CREATE FUNCTION public.can_manage_community(c uuid) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT public.is_platform_admin() OR
    public.has_community_role(c, ARRAY['owner','admin']::public.community_role[]);
$$;
CREATE FUNCTION public.can_publish_workout(c uuid) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT public.is_platform_admin() OR
    public.has_community_role(c, ARRAY['owner','admin','coach']::public.community_role[]);
$$;

-- Every membership write updates the parent, serializing owner changes,
-- including trusted SQL. The real version write also forces stale REPEATABLE
-- READ/SERIALIZABLE transactions to retry rather than count obsolete owners.
-- No community deletion/cascade API is exposed.
CREATE FUNCTION public.guard_last_owner() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  IF TG_OP = 'UPDATE' AND
     (NEW.community_id <> OLD.community_id OR NEW.user_id <> OLD.user_id) THEN
    RAISE EXCEPTION 'membership identity is immutable';
  END IF;
  UPDATE public.communities SET membership_revision = membership_revision + 1
    WHERE id = CASE WHEN TG_OP = 'INSERT' THEN NEW.community_id ELSE OLD.community_id END;
  IF TG_OP <> 'INSERT' AND OLD.role = 'owner' THEN
    IF TG_OP = 'DELETE' OR NEW.role <> 'owner' THEN
      IF NOT EXISTS (SELECT 1 FROM public.memberships
        WHERE community_id = OLD.community_id AND role = 'owner' AND user_id <> OLD.user_id) THEN
        RAISE EXCEPTION 'last owner cannot be removed' USING ERRCODE = '23514';
      END IF;
    END IF;
  END IF;
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER memberships_last_owner BEFORE INSERT OR UPDATE OR DELETE ON public.memberships
FOR EACH ROW EXECUTE FUNCTION public.guard_last_owner();

CREATE FUNCTION public.reject_change() RETURNS trigger
LANGUAGE plpgsql SET search_path = '' AS $$
BEGIN RAISE EXCEPTION '% is append-only', TG_TABLE_NAME USING ERRCODE = '42501'; END $$;
CREATE TRIGGER workout_versions_immutable BEFORE UPDATE OR DELETE ON public.workout_versions
FOR EACH ROW EXECUTE FUNCTION public.reject_change();
CREATE TRIGGER audit_log_immutable BEFORE UPDATE OR DELETE ON public.audit_log
FOR EACH ROW EXECUTE FUNCTION public.reject_change();
CREATE TRIGGER training_changes_immutable BEFORE UPDATE OR DELETE ON public.training_changes
FOR EACH ROW EXECUTE FUNCTION public.reject_change();
CREATE TRIGGER receipts_immutable BEFORE UPDATE OR DELETE ON public.mutation_receipts
FOR EACH ROW EXECUTE FUNCTION public.reject_change();
CREATE TRIGGER conflicts_immutable BEFORE UPDATE OR DELETE ON public.training_conflicts
FOR EACH ROW EXECUTE FUNCTION public.reject_change();

CREATE FUNCTION public.append_audit() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE r jsonb;
BEGIN
  IF TG_OP = 'DELETE' THEN r := to_jsonb(OLD); ELSE r := to_jsonb(NEW); END IF;
  INSERT INTO public.audit_log(actor_id, community_id, table_name, operation, record_id)
  VALUES (auth.uid(),
    CASE WHEN TG_TABLE_NAME = 'communities' THEN (r->>'id')::uuid
      ELSE (r->>'community_id')::uuid END,
    TG_TABLE_NAME, TG_OP, coalesce(r->>'id', r->>'user_id'));
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  RETURN NEW;
END $$;
DO $$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['communities','memberships','invitations','workout_versions',
    'sync_settings','training_entities','training_conflicts','public_snapshots','platform_admins'] LOOP
    EXECUTE format('CREATE TRIGGER audit_write AFTER INSERT OR UPDATE OR DELETE ON public.%I
      FOR EACH ROW EXECUTE FUNCTION public.append_audit()', t);
  END LOOP;
END $$;

CREATE FUNCTION public.create_community(p_name text) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id(); c uuid;
BEGIN
  INSERT INTO public.communities(name, created_by) VALUES (p_name, u) RETURNING id INTO c;
  INSERT INTO public.memberships(community_id, user_id, role) VALUES (c, u, 'owner');
  RETURN c;
END $$;
CREATE FUNCTION public.update_community(p_community uuid, p_name text, p_accent_color text, p_logo_path text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  PERFORM public.current_user_id();
  PERFORM 1 FROM public.communities WHERE id = p_community FOR UPDATE;
  IF NOT public.can_manage_community(p_community) THEN
    RAISE EXCEPTION 'community administration required' USING ERRCODE = '42501';
  END IF;
  IF p_logo_path IS NOT NULL AND NOT EXISTS (
    SELECT 1 FROM storage.objects WHERE bucket_id = 'community-logos' AND name = p_logo_path
      AND metadata->>'server_validated' = 'true'
  ) THEN RAISE EXCEPTION 'logo must be validated by the trusted upload service'; END IF;
  UPDATE public.communities SET name = p_name, accent_color = p_accent_color, logo_path = p_logo_path
    WHERE id = p_community;
END $$;
CREATE FUNCTION public.set_member_role(p_community uuid, p_user uuid, p_role public.community_role)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE old_role public.community_role; privileged boolean;
BEGIN
  PERFORM public.current_user_id();
  PERFORM 1 FROM public.communities WHERE id = p_community FOR UPDATE;
  IF NOT public.can_manage_community(p_community) THEN
    RAISE EXCEPTION 'community administration required' USING ERRCODE = '42501';
  END IF;
  SELECT role INTO old_role FROM public.memberships
    WHERE community_id = p_community AND user_id = p_user;
  IF NOT FOUND THEN RAISE EXCEPTION 'member not found'; END IF;
  privileged := public.is_platform_admin() OR
    public.has_community_role(p_community, ARRAY['owner']::public.community_role[]);
  IF NOT privileged AND (old_role IN ('owner','admin') OR p_role IN ('owner','admin')) THEN
    RAISE EXCEPTION 'only owners may manage privileged roles' USING ERRCODE = '42501';
  END IF;
  IF p_role IS NULL THEN
    DELETE FROM public.memberships WHERE community_id = p_community AND user_id = p_user;
  ELSE
    UPDATE public.memberships SET role = p_role WHERE community_id = p_community AND user_id = p_user;
  END IF;
END $$;
CREATE FUNCTION public.leave_community(p_community uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id();
BEGIN
  PERFORM 1 FROM public.communities WHERE id = p_community FOR UPDATE;
  DELETE FROM public.memberships WHERE community_id = p_community AND user_id = u;
END $$;

CREATE FUNCTION public.create_invitation(p_community uuid, p_email text DEFAULT NULL,
  p_expires_at timestamptz DEFAULT now() + interval '7 days') RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id(); token text; invitation_id uuid;
BEGIN
  PERFORM 1 FROM public.communities WHERE id = p_community FOR UPDATE;
  IF NOT public.can_manage_community(p_community) THEN
    RAISE EXCEPTION 'community administration required' USING ERRCODE = '42501';
  END IF;
  IF p_expires_at IS NULL OR p_expires_at <= now() OR p_expires_at > now() + interval '30 days' THEN
    RAISE EXCEPTION 'invitation expiry must be within 30 days';
  END IF;
  token := encode(extensions.gen_random_bytes(32), 'hex');
  INSERT INTO public.invitations(community_id, token_hash, email, created_by, expires_at)
    VALUES (p_community, extensions.digest(token, 'sha256'), nullif(lower(trim(p_email)), ''), u, p_expires_at)
    RETURNING id INTO invitation_id;
  RETURN jsonb_build_object('id', invitation_id, 'token', token);
END $$;
CREATE FUNCTION public.revoke_invitation(p_invitation uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE c uuid;
BEGIN
  PERFORM public.current_user_id();
  SELECT community_id INTO c FROM public.invitations WHERE id = p_invitation;
  PERFORM 1 FROM public.communities WHERE id = c FOR UPDATE;
  IF NOT public.can_manage_community(c) THEN
    RAISE EXCEPTION 'community administration required' USING ERRCODE = '42501';
  END IF;
  UPDATE public.invitations SET revoked_at = now() WHERE id = p_invitation;
END $$;
CREATE FUNCTION public.join_community(p_token text) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id(); inv public.invitations; c uuid;
BEGIN
  IF p_token IS NULL OR length(p_token) <> 64 THEN RAISE EXCEPTION 'invalid invitation'; END IF;
  SELECT community_id INTO c FROM public.invitations WHERE token_hash = extensions.digest(p_token, 'sha256');
  -- Lock ordering is always community, then invitation.
  PERFORM 1 FROM public.communities WHERE id = c FOR UPDATE;
  SELECT * INTO inv FROM public.invitations
    WHERE token_hash = extensions.digest(p_token, 'sha256') FOR UPDATE;
  IF NOT FOUND OR inv.revoked_at IS NOT NULL OR inv.accepted_at IS NOT NULL OR inv.expires_at <= now() THEN
    RAISE EXCEPTION 'invalid invitation';
  END IF;
  IF inv.email IS NOT NULL AND inv.email IS DISTINCT FROM lower(auth.jwt()->>'email') THEN
    RAISE EXCEPTION 'invitation is for another email' USING ERRCODE = '42501';
  END IF;
  INSERT INTO public.memberships(community_id, user_id, role) VALUES (inv.community_id, u, 'member')
    ON CONFLICT (community_id, user_id) DO NOTHING;
  UPDATE public.invitations SET accepted_by = u, accepted_at = now() WHERE id = inv.id;
  RETURN inv.community_id;
END $$;

CREATE FUNCTION public.publish_workout(p_community uuid, p_title text, p_content jsonb,
  p_available_at timestamptz DEFAULT now(), p_workout uuid DEFAULT NULL) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id(); w uuid := p_workout; v integer; result uuid;
BEGIN
  PERFORM 1 FROM public.communities WHERE id = p_community FOR UPDATE;
  IF NOT public.can_publish_workout(p_community) THEN
    RAISE EXCEPTION 'publishing role required' USING ERRCODE = '42501';
  END IF;
  IF w IS NULL THEN
    INSERT INTO public.workouts(community_id, created_by) VALUES (p_community, u) RETURNING id INTO w;
  ELSE
    PERFORM 1 FROM public.workouts WHERE id = w AND community_id = p_community FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'workout not found in community'; END IF;
  END IF;
  SELECT coalesce(max(version), 0) + 1 INTO v FROM public.workout_versions WHERE workout_id = w;
  INSERT INTO public.workout_versions(workout_id, community_id, version, title, content, published_by, available_at)
    VALUES (w, p_community, v, p_title, p_content, u, p_available_at) RETURNING id INTO result;
  RETURN result;
END $$;

CREATE FUNCTION public.set_sync_enabled(p_enabled boolean) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id();
BEGIN
  INSERT INTO public.sync_settings(user_id, enabled) VALUES (u, p_enabled)
    ON CONFLICT (user_id) DO UPDATE SET enabled = EXCLUDED.enabled;
END $$;

-- No client timestamps participate in ordering. A locked per-user counter is
-- transactional: unlike a sequence/identity, later cursors cannot commit first.
-- Tombstones, change history, conflicts and receipts have no automatic expiry.
-- Resolve a conflict by explicitly submitting a new mutation at the current
-- revision; the original two snapshots remain immutable.
CREATE FUNCTION public.mutate_training(p_mutation uuid, p_entity uuid, p_kind text,
  p_expected_revision bigint, p_payload jsonb, p_deleted boolean DEFAULT false) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
  u uuid := public.current_user_id(); settings public.sync_settings;
  e public.training_entities; receipt public.mutation_receipts;
  request_hash bytea; result jsonb; current_snapshot jsonb; submitted jsonb;
  seq bigint; conflict uuid; found_entity boolean;
BEGIN
  IF p_mutation IS NULL OR p_entity IS NULL OR p_kind IS NULL OR
    p_kind NOT IN ('session','exercise','routine','body_metric') OR
    p_expected_revision IS NULL OR p_expected_revision < 0 OR p_deleted IS NULL OR
    p_payload IS NULL OR jsonb_typeof(p_payload) <> 'object' OR octet_length(p_payload::text) > 262144 THEN
    RAISE EXCEPTION 'invalid training mutation';
  END IF;
  SELECT * INTO settings FROM public.sync_settings WHERE user_id = u FOR UPDATE;
  IF NOT FOUND OR NOT settings.enabled THEN
    RAISE EXCEPTION 'sync is not enabled' USING ERRCODE = '42501';
  END IF;
  request_hash := extensions.digest(jsonb_build_object('entity', p_entity, 'kind', p_kind,
    'expected_revision', p_expected_revision, 'payload', p_payload, 'deleted', p_deleted)::text, 'sha256');
  SELECT * INTO receipt FROM public.mutation_receipts WHERE user_id = u AND mutation_id = p_mutation;
  IF FOUND THEN
    IF receipt.request_hash <> request_hash THEN RAISE EXCEPTION 'mutation ID reused with different input'; END IF;
    RETURN receipt.result;
  END IF;
  SELECT * INTO e FROM public.training_entities WHERE user_id = u AND id = p_entity;
  found_entity := FOUND;
  IF found_entity THEN current_snapshot := to_jsonb(e) - 'user_id'; END IF;
  submitted := jsonb_build_object('id', p_entity, 'kind', p_kind, 'payload', p_payload,
    'deleted', p_deleted, 'expected_revision', p_expected_revision);
  seq := settings.head_sequence + 1;
  UPDATE public.sync_settings SET head_sequence = seq WHERE user_id = u;
  IF p_expected_revision <> coalesce(e.revision, 0) OR (found_entity AND p_kind <> e.kind) THEN
    INSERT INTO public.training_conflicts(user_id, entity_id, expected_revision, server_snapshot, submitted_snapshot)
      VALUES (u, p_entity, p_expected_revision, current_snapshot, submitted) RETURNING id INTO conflict;
    INSERT INTO public.training_changes(user_id, sequence, entity_id, revision, event_kind, snapshot, conflict_id)
      VALUES (u, seq, p_entity, coalesce(e.revision, 0), 'conflict', current_snapshot, conflict);
    result := jsonb_build_object('status', 'conflict', 'conflict_id', conflict,
      'server_sequence', seq, 'server', current_snapshot, 'submitted', submitted);
  ELSE
    INSERT INTO public.training_entities(user_id, id, kind, revision, server_sequence, payload, deleted_at)
      VALUES (u, p_entity, p_kind, 1, seq, CASE WHEN p_deleted THEN '{}'::jsonb ELSE p_payload END,
        CASE WHEN p_deleted THEN now() END)
      ON CONFLICT (user_id, id) DO UPDATE SET
        revision = public.training_entities.revision + 1, server_sequence = seq,
        payload = EXCLUDED.payload, deleted_at = EXCLUDED.deleted_at, updated_at = now()
      RETURNING * INTO e;
    current_snapshot := to_jsonb(e) - 'user_id';
    INSERT INTO public.training_changes(user_id, sequence, entity_id, revision, event_kind, snapshot)
      VALUES (u, seq, p_entity, e.revision, CASE WHEN p_deleted THEN 'delete' ELSE 'upsert' END, current_snapshot);
    result := jsonb_build_object('status', 'applied', 'server_sequence', seq, 'entity', current_snapshot);
  END IF;
  INSERT INTO public.mutation_receipts(user_id, mutation_id, request_hash, result)
    VALUES (u, p_mutation, request_hash, result);
  RETURN result;
END $$;

CREATE FUNCTION public.pull_training(p_after bigint DEFAULT 0, p_limit integer DEFAULT 200)
RETURNS SETOF public.training_changes
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id();
BEGIN
  IF p_after IS NULL OR p_after < 0 OR p_limit IS NULL OR p_limit < 1 OR p_limit > 1000 THEN
    RAISE EXCEPTION 'invalid cursor or page size';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM public.sync_settings WHERE user_id = u AND enabled) THEN
    RAISE EXCEPTION 'sync is not enabled' USING ERRCODE = '42501';
  END IF;
  RETURN QUERY SELECT * FROM public.training_changes
    WHERE user_id = u AND sequence > p_after ORDER BY sequence LIMIT p_limit;
END $$;
-- Cursor = last returned sequence, not wall clock and not a global maximum.
-- Disabling sync stops RPC reads/writes; already uploaded data is retained.
-- Account switching must clear/isolate all client caches and cursors by user ID.

-- Construct an allowlisted, immutable snapshot. Never strip a few keys from a
-- raw private object: new private fields must not silently become public.
CREATE FUNCTION public.sanitize_snapshot(p jsonb, names boolean, loads boolean, notes boolean)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE SET search_path = '' AS $$
DECLARE result jsonb := '{"schema_version":1}'::jsonb;
  exercises jsonb := '[]'::jsonb; sets jsonb; ex jsonb; s jsonb; clean_ex jsonb; clean_set jsonb;
BEGIN
  IF names AND jsonb_typeof(p->'name') = 'string' THEN
    result := result || jsonb_build_object('name', left(p->>'name', 200));
  END IF;
  IF notes AND jsonb_typeof(p->'notes') = 'string' THEN
    result := result || jsonb_build_object('notes', left(p->>'notes', 4000));
  END IF;
  IF jsonb_typeof(p->'exercises') = 'array' THEN
    FOR ex IN SELECT value FROM jsonb_array_elements(p->'exercises') LIMIT 200 LOOP
      clean_ex := '{}'::jsonb; sets := '[]'::jsonb;
      IF names AND jsonb_typeof(ex->'name') = 'string' THEN
        clean_ex := clean_ex || jsonb_build_object('name', left(ex->>'name', 200));
      END IF;
      IF notes AND jsonb_typeof(ex->'notes') = 'string' THEN
        clean_ex := clean_ex || jsonb_build_object('notes', left(ex->>'notes', 4000));
      END IF;
      IF jsonb_typeof(ex->'sets') = 'array' THEN
        FOR s IN SELECT value FROM jsonb_array_elements(ex->'sets') LIMIT 200 LOOP
          clean_set := '{}'::jsonb;
          IF jsonb_typeof(s->'reps') = 'number' THEN
            clean_set := clean_set || jsonb_build_object('reps', s->'reps');
          END IF;
          IF jsonb_typeof(s->'duration_seconds') = 'number' THEN
            clean_set := clean_set || jsonb_build_object('duration_seconds', s->'duration_seconds');
          END IF;
          IF loads AND jsonb_typeof(s->'load') = 'number' THEN
            clean_set := clean_set || jsonb_build_object('load', s->'load');
          END IF;
          IF notes AND jsonb_typeof(s->'notes') = 'string' THEN
            clean_set := clean_set || jsonb_build_object('notes', left(s->>'notes', 4000));
          END IF;
          sets := sets || jsonb_build_array(clean_set);
        END LOOP;
      END IF;
      exercises := exercises || jsonb_build_array(clean_ex || jsonb_build_object('sets', sets));
    END LOOP;
  END IF;
  RETURN result || jsonb_build_object('exercises', exercises);
END $$;
CREATE FUNCTION public.create_public_snapshot(p_entity uuid, p_expires_at timestamptz,
  p_include_name boolean DEFAULT false, p_include_load boolean DEFAULT false,
  p_include_notes boolean DEFAULT false) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id(); e public.training_entities; token text; snapshot_id uuid;
BEGIN
  IF p_expires_at IS NULL OR p_expires_at <= now() OR p_expires_at > now() + interval '90 days'
    OR p_include_name IS NULL OR p_include_load IS NULL OR p_include_notes IS NULL THEN
    RAISE EXCEPTION 'invalid snapshot controls or expiry';
  END IF;
  SELECT * INTO e FROM public.training_entities WHERE user_id = u AND id = p_entity AND deleted_at IS NULL;
  IF NOT FOUND OR e.kind NOT IN ('session','routine') THEN RAISE EXCEPTION 'shareable training entity not found'; END IF;
  token := encode(extensions.gen_random_bytes(32), 'hex');
  INSERT INTO public.public_snapshots(user_id, token_hash, payload, include_name, include_load, include_notes, expires_at)
    VALUES (u, extensions.digest(token, 'sha256'),
      public.sanitize_snapshot(e.payload, p_include_name, p_include_load, p_include_notes),
      p_include_name, p_include_load, p_include_notes, p_expires_at)
    RETURNING id INTO snapshot_id;
  RETURN jsonb_build_object('id', snapshot_id, 'token', token, 'expires_at', p_expires_at);
END $$;
CREATE FUNCTION public.revoke_public_snapshot(p_snapshot uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id();
BEGIN
  UPDATE public.public_snapshots SET revoked_at = now() WHERE id = p_snapshot AND user_id = u;
END $$;
CREATE FUNCTION public.get_public_snapshot(p_token text) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = '' AS $$
  SELECT payload FROM public.public_snapshots
    WHERE length(p_token) = 64 AND token_hash = extensions.digest(p_token, 'sha256')
      AND revoked_at IS NULL AND expires_at > now();
$$;

ALTER TABLE public.platform_admins ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.communities ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.memberships ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.invitations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.workouts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.workout_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.sync_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.training_entities ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.training_conflicts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.training_changes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.mutation_receipts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.public_snapshots ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.audit_log ENABLE ROW LEVEL SECURITY;

CREATE POLICY communities_read ON public.communities FOR SELECT TO authenticated USING (
  public.is_platform_admin() OR public.has_community_role(id, enum_range(NULL::public.community_role)));
CREATE POLICY memberships_read ON public.memberships FOR SELECT TO authenticated USING (
  public.is_platform_admin() OR public.has_community_role(community_id, enum_range(NULL::public.community_role)));
CREATE POLICY invitations_read ON public.invitations FOR SELECT TO authenticated
  USING (public.can_manage_community(community_id));
CREATE POLICY workouts_read ON public.workouts FOR SELECT TO authenticated USING (
  public.is_platform_admin() OR public.has_community_role(community_id, enum_range(NULL::public.community_role)));
CREATE POLICY versions_read ON public.workout_versions FOR SELECT TO authenticated USING (
  public.can_publish_workout(community_id) OR (available_at <= now() AND
    public.has_community_role(community_id, enum_range(NULL::public.community_role))));
CREATE POLICY sync_settings_read ON public.sync_settings FOR SELECT TO authenticated USING (user_id = auth.uid());
CREATE POLICY training_entities_read ON public.training_entities FOR SELECT TO authenticated USING (user_id = auth.uid());
CREATE POLICY training_conflicts_read ON public.training_conflicts FOR SELECT TO authenticated USING (user_id = auth.uid());
CREATE POLICY training_changes_read ON public.training_changes FOR SELECT TO authenticated USING (user_id = auth.uid());
CREATE POLICY mutation_receipts_read ON public.mutation_receipts FOR SELECT TO authenticated USING (user_id = auth.uid());
CREATE POLICY public_snapshots_read ON public.public_snapshots FOR SELECT TO authenticated USING (user_id = auth.uid());
CREATE POLICY audit_read ON public.audit_log FOR SELECT TO authenticated USING (
  actor_id = auth.uid() OR (community_id IS NOT NULL AND public.can_manage_community(community_id)));

-- Private bucket. MIME and byte limits are only transport constraints, NOT proof
-- of image content or dimensions. No authenticated INSERT/UPDATE/DELETE policy:
-- direct client uploads are intentionally blocked. A trusted Edge/server upload
-- service (not included in this SQL backend) must decode/re-encode raster images,
-- enforce dimensions/pixel limits, strip metadata, generate UUID filenames and
-- set metadata.server_validated=true using service credentials. Only then can
-- update_community attach an object. Never put service credentials in clients.
INSERT INTO storage.buckets(id, name, public, file_size_limit, allowed_mime_types)
VALUES ('community-logos', 'community-logos', false, 2097152,
  ARRAY['image/png','image/jpeg','image/webp']);
CREATE POLICY community_logos_read ON storage.objects FOR SELECT TO authenticated USING (
  bucket_id = 'community-logos' AND EXISTS (
    SELECT 1 FROM public.communities c WHERE c.logo_path = storage.objects.name
      AND (public.is_platform_admin() OR
        public.has_community_role(c.id, enum_range(NULL::public.community_role)))
  )
);
-- This migration assumes a fresh project: do not add broader storage policies
-- later, since permissive PostgreSQL policies are combined with OR.

-- SECURITY DEFINER functions are owned by the trusted migration role and all
-- object references are schema-qualified with a fixed empty search_path.
-- Revoke Supabase's default table/function privileges before allowlisting.
REVOKE ALL ON public.platform_admins, public.communities, public.memberships,
  public.invitations, public.workouts, public.workout_versions, public.sync_settings,
  public.training_entities, public.training_conflicts, public.training_changes,
  public.mutation_receipts, public.public_snapshots, public.audit_log FROM PUBLIC, anon, authenticated;
REVOKE ALL ON SEQUENCE public.audit_log_id_seq FROM PUBLIC, anon, authenticated;
GRANT SELECT ON public.communities, public.memberships, public.workouts,
  public.workout_versions, public.sync_settings, public.training_entities,
  public.training_conflicts, public.training_changes, public.mutation_receipts,
  public.public_snapshots, public.audit_log TO authenticated;
-- Hashes are intentionally not part of the invitation listing API.
GRANT SELECT (id, community_id, email, created_by, created_at, expires_at, revoked_at, accepted_by, accepted_at)
  ON public.invitations TO authenticated;

REVOKE ALL ON FUNCTION public.current_user_id(), public.is_platform_admin(),
  public.has_community_role(uuid,public.community_role[]), public.can_manage_community(uuid),
  public.can_publish_workout(uuid), public.guard_last_owner(), public.reject_change(),
  public.append_audit(), public.create_community(text), public.update_community(uuid,text,text,text),
  public.set_member_role(uuid,uuid,public.community_role), public.leave_community(uuid),
  public.create_invitation(uuid,text,timestamptz), public.revoke_invitation(uuid),
  public.join_community(text), public.publish_workout(uuid,text,jsonb,timestamptz,uuid),
  public.set_sync_enabled(boolean), public.mutate_training(uuid,uuid,text,bigint,jsonb,boolean),
  public.pull_training(bigint,integer), public.sanitize_snapshot(jsonb,boolean,boolean,boolean),
  public.create_public_snapshot(uuid,timestamptz,boolean,boolean,boolean),
  public.revoke_public_snapshot(uuid), public.get_public_snapshot(text)
  FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.is_platform_admin(),
  public.has_community_role(uuid,public.community_role[]), public.can_manage_community(uuid),
  public.can_publish_workout(uuid), public.create_community(text),
  public.update_community(uuid,text,text,text), public.set_member_role(uuid,uuid,public.community_role),
  public.leave_community(uuid), public.create_invitation(uuid,text,timestamptz),
  public.revoke_invitation(uuid), public.join_community(text),
  public.publish_workout(uuid,text,jsonb,timestamptz,uuid), public.set_sync_enabled(boolean),
  public.mutate_training(uuid,uuid,text,bigint,jsonb,boolean), public.pull_training(bigint,integer),
  public.create_public_snapshot(uuid,timestamptz,boolean,boolean,boolean),
  public.revoke_public_snapshot(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_public_snapshot(text) TO anon, authenticated;
COMMIT;
