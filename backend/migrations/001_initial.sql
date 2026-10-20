-- Apply as the database owner to a fresh Supabase project.
-- auth.uid()/auth.jwt() must come from Supabase's trusted JWT gateway, never
-- from a direct database login allowed to set arbitrary request.jwt.claims.
-- Production: psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 \
--   -f backend/migrations/001_initial.sql
-- DATABASE_URL is a trusted migration-owner connection, not a browser/mobile
-- setting. This SQL-only backend needs no .env file or service key in clients.
-- Platform admins are application roles, not database/service_role bypass roles.
-- Mobile cloud transport is not implemented by this migration: these are
-- server-only primitives. Account deletion/data erasure is explicitly deferred;
-- there is no delete-account RPC and no automatic history/conflict/receipt purge.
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
  archived_at timestamptz,
  UNIQUE (id, community_id)
);
CREATE TABLE public.workout_drafts (
  workout_id uuid PRIMARY KEY,
  community_id uuid NOT NULL,
  title text NOT NULL CHECK (length(title) BETWEEN 1 AND 200),
  content jsonb NOT NULL CHECK (jsonb_typeof(content) = 'object' AND octet_length(content::text) <= 262144),
  revision bigint NOT NULL CHECK (revision > 0),
  updated_by uuid NOT NULL REFERENCES auth.users(id),
  updated_at timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (workout_id, community_id) REFERENCES public.workouts(id, community_id)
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
  kind text NOT NULL CHECK (kind IN ('movement', 'workout', 'session', 'result', 'profile')),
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
    TG_TABLE_NAME, TG_OP, coalesce(r->>'id', r->>'workout_id', r->>'user_id'));
  IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
  RETURN NEW;
END $$;
DO $$
DECLARE t text;
BEGIN
  FOREACH t IN ARRAY ARRAY['communities','memberships','invitations','workout_versions',
    'workouts','workout_drafts','sync_settings','training_entities','training_conflicts',
    'public_snapshots','platform_admins'] LOOP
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

-- Mirrors Workout.fromJson and its Movement/Section/Prescription constructors
-- in packages/training_domain. Null optional fields use the same defaults.
-- These internal validators are not granted to API roles.
CREATE FUNCTION public.require_json_text(j jsonb, k text, required boolean DEFAULT false,
  nonempty boolean DEFAULT true) RETURNS void
LANGUAGE plpgsql IMMUTABLE SET search_path = '' AS $$
BEGIN
  IF j->k IS NULL OR j->k = 'null'::jsonb THEN
    IF required THEN RAISE EXCEPTION 'missing text field %', k; END IF;
  ELSIF jsonb_typeof(j->k) <> 'string' OR
    (nonempty AND length(regexp_replace(j->>k, '[[:space:]]', '', 'g')) = 0) THEN
    RAISE EXCEPTION 'invalid text field %', k;
  END IF;
END $$;
CREATE FUNCTION public.require_json_quantity(j jsonb, k text, positive boolean DEFAULT false,
  required boolean DEFAULT false) RETURNS void
LANGUAGE plpgsql IMMUTABLE SET search_path = '' AS $$
BEGIN
  IF j->k IS NULL OR j->k = 'null'::jsonb THEN
    IF required THEN RAISE EXCEPTION 'missing quantity %', k; END IF;
  ELSIF jsonb_typeof(j->k) <> 'number' OR (j->k)::text !~ '^(0|[1-9][0-9]*)$' THEN
    RAISE EXCEPTION 'quantity % must be a nonnegative integer', k;
  ELSIF (j->>k)::numeric > 9223372036854775807 OR (positive AND (j->>k)::numeric = 0) THEN
    RAISE EXCEPTION 'quantity % is out of range', k;
  END IF;
END $$;
CREATE FUNCTION public.validate_workout_content(p jsonb) RETURNS void
LANGUAGE plpgsql IMMUTABLE SET search_path = '' AS $$
DECLARE
  m jsonb; s jsonb; r jsonb; v jsonb; k text; f text; scoring text;
  movement_ids text[] := '{}'; section_ids text[] := '{}'; prescription_ids text[];
  seen text[]; supported boolean; notes_only boolean := true;
BEGIN
  IF p IS NULL OR jsonb_typeof(p) <> 'object' OR octet_length(p::text) > 262144 OR
    (p->'schemaVersion') IS DISTINCT FROM '1'::jsonb THEN
    RAISE EXCEPTION 'workout requires schemaVersion 1 JSON object (maximum 256 KiB)';
  END IF;
  PERFORM public.require_json_text(p,'id',true);
  PERFORM public.require_json_text(p,'title',true);
  FOREACH k IN ARRAY ARRAY['category','source','difficulty','sourceReference','benchmarkKey','parentId','ownerId'] LOOP
    PERFORM public.require_json_text(p,k);
  END LOOP;
  PERFORM public.require_json_text(p,'notes',false,false);
  PERFORM public.require_json_quantity(p,'version',true);
  IF p->>'parentId' = p->>'id' THEN RAISE EXCEPTION 'workout cannot be its own parent'; END IF;
  IF p->'incomplete' IS NOT NULL AND p->'incomplete' <> 'null'::jsonb
    AND jsonb_typeof(p->'incomplete') <> 'boolean' THEN RAISE EXCEPTION 'incomplete must be boolean'; END IF;
  FOREACH k IN ARRAY ARRAY['equipment','tags'] LOOP
    IF p->k IS NOT NULL AND p->k <> 'null'::jsonb THEN
      IF jsonb_typeof(p->k) <> 'array' THEN RAISE EXCEPTION '% must be an array', k; END IF;
      seen := '{}';
      FOR v IN SELECT value FROM jsonb_array_elements(p->k) LOOP
        IF jsonb_typeof(v) <> 'string' OR
          length(regexp_replace(v #>> '{}', '[[:space:]]', '', 'g')) = 0 OR (v #>> '{}') = ANY(seen) THEN
          RAISE EXCEPTION '% requires unique nonempty strings', k;
        END IF;
        seen := array_append(seen, v #>> '{}');
      END LOOP;
    END IF;
  END LOOP;
  scoring := p->>'scoring';
  IF scoring IS NULL OR scoring NOT IN ('none','time','roundsReps','load','reps','distance','calories','passFail') THEN
    RAISE EXCEPTION 'unknown workout scoring';
  END IF;
  IF jsonb_typeof(p->'movements') IS DISTINCT FROM 'array' OR
    jsonb_typeof(p->'sections') IS DISTINCT FROM 'array' OR jsonb_array_length(p->'sections') = 0 THEN
    RAISE EXCEPTION 'workout requires movements array and nonempty sections array';
  END IF;
  FOR m IN SELECT value FROM jsonb_array_elements(p->'movements') LOOP
    IF jsonb_typeof(m) <> 'object' THEN RAISE EXCEPTION 'movement must be an object'; END IF;
    PERFORM public.require_json_text(m,'id',true);
    IF (m->>'id') = ANY(movement_ids) THEN RAISE EXCEPTION 'duplicate movement ID'; END IF;
    movement_ids := array_append(movement_ids, m->>'id');
    IF m->>'source' IS NULL OR m->>'source' NOT IN ('original','user','imported') THEN
      RAISE EXCEPTION 'unknown movement source';
    END IF;
    IF jsonb_typeof(m->'labels') IS DISTINCT FROM 'object' OR m->'labels' = '{}'::jsonb THEN
      RAISE EXCEPTION 'movement requires localized labels';
    END IF;
    IF EXISTS (SELECT 1 FROM jsonb_each(m->'labels') e
      WHERE length(regexp_replace(e.key, '[[:space:]]', '', 'g')) = 0 OR jsonb_typeof(e.value) <> 'string'
      OR length(regexp_replace(e.value #>> '{}', '[[:space:]]', '', 'g')) = 0) THEN
      RAISE EXCEPTION 'movement labels must be nonempty strings';
    END IF;
    FOREACH k IN ARRAY ARRAY['category','parentId','ownerId','sourceReference'] LOOP
      PERFORM public.require_json_text(m,k);
    END LOOP;
    IF m->>'parentId' = m->>'id' THEN RAISE EXCEPTION 'movement cannot be its own parent'; END IF;
    IF m->'bodyweight' IS NOT NULL AND m->'bodyweight' <> 'null'::jsonb
      AND jsonb_typeof(m->'bodyweight') <> 'boolean' THEN RAISE EXCEPTION 'bodyweight must be boolean'; END IF;
    IF m->'defaultUnit' IS NOT NULL AND m->'defaultUnit' <> 'null'::jsonb AND
      (jsonb_typeof(m->'defaultUnit') <> 'string' OR
        m->>'defaultUnit' NOT IN ('reps','g','kg','lb','ms','s','min','mm','m','km','calories','rounds')) THEN
      RAISE EXCEPTION 'unknown movement default unit';
    END IF;
    IF m->'loadType' IS NOT NULL AND m->'loadType' <> 'null'::jsonb AND
      (jsonb_typeof(m->'loadType') <> 'string' OR
        m->>'loadType' NOT IN ('external','bodyweight','assisted','machine')) THEN
      RAISE EXCEPTION 'unknown movement load type';
    END IF;
    IF m->'bodyweight' = 'true'::jsonb AND m->>'loadType' = 'machine' THEN
      RAISE EXCEPTION 'machine load cannot also be bodyweight';
    END IF;
    IF m->'trackedMetrics' IS NOT NULL AND m->'trackedMetrics' <> 'null'::jsonb THEN
      IF jsonb_typeof(m->'trackedMetrics') <> 'array' OR jsonb_array_length(m->'trackedMetrics') = 0 THEN
        RAISE EXCEPTION 'tracked metrics must be a nonempty array';
      END IF;
      seen := '{}';
      FOR v IN SELECT value FROM jsonb_array_elements(m->'trackedMetrics') LOOP
        IF jsonb_typeof(v) <> 'string' OR (v #>> '{}') NOT IN
          ('loadGrams','durationMs','distanceMm','reps','calories','rounds') OR (v #>> '{}') = ANY(seen) THEN
          RAISE EXCEPTION 'tracked metrics must be known and unique';
        END IF;
        seen := array_append(seen, v #>> '{}');
      END LOOP;
    END IF;
  END LOOP;
  supported := scoring = 'none';
  FOR s IN SELECT value FROM jsonb_array_elements(p->'sections') LOOP
    IF jsonb_typeof(s) <> 'object' THEN RAISE EXCEPTION 'section must be an object'; END IF;
    PERFORM public.require_json_text(s,'id',true);
    PERFORM public.require_json_text(s,'title',true,false);
    PERFORM public.require_json_text(s,'notes',false,false);
    IF (s->>'id') = ANY(section_ids) THEN RAISE EXCEPTION 'duplicate section ID'; END IF;
    section_ids := array_append(section_ids, s->>'id');
    f := s->>'format';
    IF f IS NULL OR f NOT IN ('strength','forTime','amrap','emom','intervals','tabata','chipper',
      'maxEffort','cardio','notes','free') THEN RAISE EXCEPTION 'unknown workout format'; END IF;
    notes_only := notes_only AND f = 'notes';
    supported := supported OR f = 'free' OR CASE f
      WHEN 'strength' THEN scoring IN ('load','reps','passFail')
      WHEN 'forTime' THEN scoring IN ('time','passFail')
      WHEN 'chipper' THEN scoring IN ('time','passFail')
      WHEN 'amrap' THEN scoring IN ('roundsReps','reps','distance','calories')
      WHEN 'emom' THEN scoring IN ('reps','load','passFail')
      WHEN 'intervals' THEN scoring IN ('time','reps','distance','calories','passFail')
      WHEN 'tabata' THEN scoring IN ('time','reps','distance','calories','passFail')
      WHEN 'maxEffort' THEN scoring IN ('load','reps','distance','calories','time')
      WHEN 'cardio' THEN scoring IN ('time','distance','calories')
      ELSE false END;
    FOREACH k IN ARRAY ARRAY['rounds','durationMs','workMs','timeCapMs'] LOOP
      PERFORM public.require_json_quantity(s,k,true);
    END LOOP;
    PERFORM public.require_json_quantity(s,'restMs');
    IF f = 'amrap' THEN PERFORM public.require_json_quantity(s,'durationMs',true,true); END IF;
    IF f IN ('emom','intervals','tabata') THEN
      PERFORM public.require_json_quantity(s,'rounds',true,true);
      PERFORM public.require_json_quantity(s,'workMs',true,true);
      IF f <> 'emom' THEN PERFORM public.require_json_quantity(s,'restMs',false,true); END IF;
    END IF;
    IF jsonb_typeof(s->'prescriptions') IS DISTINCT FROM 'array' THEN
      RAISE EXCEPTION 'section requires prescriptions array';
    END IF;
    IF (f = 'notes' AND jsonb_array_length(s->'prescriptions') <> 0) OR
      (f NOT IN ('notes','free') AND jsonb_array_length(s->'prescriptions') = 0) THEN
      RAISE EXCEPTION 'section workload is incompatible with format';
    END IF;
    prescription_ids := '{}';
    FOR r IN SELECT value FROM jsonb_array_elements(s->'prescriptions') LOOP
      IF jsonb_typeof(r) <> 'object' THEN RAISE EXCEPTION 'prescription must be an object'; END IF;
      PERFORM public.require_json_text(r,'id',true);
      PERFORM public.require_json_text(r,'movementId',true);
      IF (r->>'id') = ANY(prescription_ids) THEN RAISE EXCEPTION 'duplicate prescription ID'; END IF;
      prescription_ids := array_append(prescription_ids, r->>'id');
      IF NOT (r->>'movementId') = ANY(movement_ids) THEN RAISE EXCEPTION 'unknown prescription movement'; END IF;
      FOREACH k IN ARRAY ARRAY['reps','loadGrams','durationMs','distanceMm','calories'] LOOP
        PERFORM public.require_json_quantity(r,k);
      END LOOP;
    END LOOP;
  END LOOP;
  IF NOT supported OR (notes_only AND scoring <> 'none') THEN
    RAISE EXCEPTION 'scoring is incompatible with workout formats';
  END IF;
END $$;

CREATE FUNCTION public.workout_fingerprint(w jsonb) RETURNS text
LANGUAGE plpgsql IMMUTABLE SET search_path = '' AS $$
DECLARE s jsonb; r jsonb; m jsonb; k text; sections text := '['; prescriptions text; item text;
  bodyweight boolean; load_type text;
BEGIN
  FOR s IN SELECT value FROM jsonb_array_elements(w->'sections') LOOP
    prescriptions := '[';
    FOR r IN SELECT value FROM jsonb_array_elements(s->'prescriptions') LOOP
      SELECT value INTO m FROM jsonb_array_elements(w->'movements') WHERE value->>'id' = r->>'movementId';
      bodyweight := coalesce((m->>'bodyweight')::boolean, false) OR
        coalesce(m->>'loadType' IN ('bodyweight','assisted'), false);
      load_type := coalesce(m->>'loadType', CASE WHEN coalesce((m->>'bodyweight')::boolean,false)
        THEN 'bodyweight' ELSE 'external' END);
      item := '{"movementId":' || (r->'movementId')::text || ',"bodyweight":' || bodyweight::text ||
        ',"loadType":' || to_jsonb(load_type)::text;
      FOREACH k IN ARRAY ARRAY['reps','loadGrams','durationMs','distanceMm','calories'] LOOP
        item := item || ',' || to_jsonb(k)::text || ':' || coalesce((r->k)::text,'null');
      END LOOP;
      prescriptions := prescriptions || CASE WHEN prescriptions = '[' THEN '' ELSE ',' END || item || '}';
    END LOOP;
    item := '{"format":' || (s->'format')::text;
    FOREACH k IN ARRAY ARRAY['rounds','durationMs','workMs','restMs','timeCapMs'] LOOP
      item := item || ',' || to_jsonb(k)::text || ':' || coalesce((s->k)::text,'null');
    END LOOP;
    sections := sections || CASE WHEN sections = '[' THEN '' ELSE ',' END ||
      item || ',"prescriptions":' || prescriptions || ']}';
  END LOOP;
  RETURN '{"version":1,"benchmarkKey":' || coalesce((w->'benchmarkKey')::text,'null') ||
    ',"scoring":' || (w->'scoring')::text || ',"sections":' || sections || ']}';
END $$;
CREATE FUNCTION public.validate_result_content(p jsonb) RETURNS void
LANGUAGE plpgsql IMMUTABLE SET search_path = '' AS $$
DECLARE s jsonb; section jsonb; score jsonb; k text; ids text[] := '{}'; scoring text; supported boolean;
BEGIN
  IF jsonb_typeof(p) IS DISTINCT FROM 'object' OR (p->'schemaVersion') IS DISTINCT FROM '1'::jsonb THEN
    RAISE EXCEPTION 'result requires schemaVersion 1';
  END IF;
  PERFORM public.require_json_text(p,'id',true);
  PERFORM public.validate_workout_content(p->'workout');
  PERFORM public.require_json_quantity(p,'recordedAtMs',false,true);
  IF jsonb_typeof(p->'finished') IS DISTINCT FROM 'boolean' OR
    jsonb_typeof(p->'sets') IS DISTINCT FROM 'array' OR jsonb_typeof(p->'score') IS DISTINCT FROM 'object' THEN
    RAISE EXCEPTION 'invalid result sets, score or finished flag';
  END IF;
  FOR s IN SELECT value FROM jsonb_array_elements(p->'sets') LOOP
    IF jsonb_typeof(s) <> 'object' THEN RAISE EXCEPTION 'actual set must be an object'; END IF;
    PERFORM public.require_json_text(s,'id',true);
    PERFORM public.require_json_text(s,'sectionId',true);
    PERFORM public.require_json_text(s,'movementId',true);
    PERFORM public.require_json_text(s,'prescriptionId');
    IF (s->>'id') = ANY(ids) THEN RAISE EXCEPTION 'duplicate actual set ID'; END IF;
    ids := array_append(ids,s->>'id');
    FOREACH k IN ARRAY ARRAY['reps','loadGrams','durationMs','distanceMm','calories'] LOOP
      PERFORM public.require_json_quantity(s,k);
    END LOOP;
    FOREACH k IN ARRAY ARRAY['completed','successful','omitted'] LOOP
      IF jsonb_typeof(s->k) IS DISTINCT FROM 'boolean' THEN RAISE EXCEPTION 'set % must be boolean', k; END IF;
    END LOOP;
    IF (s->'omitted' = 'true'::jsonb AND (s->'completed' = 'true'::jsonb OR s->'successful' = 'true'::jsonb))
      OR (s->'successful' = 'true'::jsonb AND s->'completed' <> 'true'::jsonb) THEN
      RAISE EXCEPTION 'inconsistent actual set completion flags';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM jsonb_array_elements(p#>'{workout,movements}') m
      WHERE m.value->>'id' = s->>'movementId') THEN RAISE EXCEPTION 'unknown actual set movement'; END IF;
    SELECT value INTO section FROM jsonb_array_elements(p#>'{workout,sections}')
      WHERE value->>'id' = s->>'sectionId';
    IF NOT FOUND THEN RAISE EXCEPTION 'unknown actual set section'; END IF;
    IF s->>'prescriptionId' IS NOT NULL AND NOT EXISTS (
      SELECT 1 FROM jsonb_array_elements(section->'prescriptions') r WHERE r.value->>'id' = s->>'prescriptionId'
    ) THEN RAISE EXCEPTION 'unknown actual set prescription'; END IF;
  END LOOP;
  score := p->'score'; scoring := p#>>'{workout,scoring}';
  FOREACH k IN ARRAY ARRAY['timeMs','rounds','reps','loadGrams','distanceMm','calories'] LOOP
    PERFORM public.require_json_quantity(score,k);
  END LOOP;
  IF score->'passed' IS NOT NULL AND score->'passed' <> 'null'::jsonb
    AND jsonb_typeof(score->'passed') <> 'boolean' THEN RAISE EXCEPTION 'passed must be boolean'; END IF;
  supported := CASE scoring
    WHEN 'none' THEN true WHEN 'time' THEN coalesce((score->>'timeMs')::numeric > 0,false)
    WHEN 'roundsReps' THEN score->>'rounds' IS NOT NULL AND score->>'reps' IS NOT NULL
    WHEN 'load' THEN score->>'loadGrams' IS NOT NULL WHEN 'reps' THEN score->>'reps' IS NOT NULL
    WHEN 'distance' THEN score->>'distanceMm' IS NOT NULL WHEN 'calories' THEN score->>'calories' IS NOT NULL
    WHEN 'passFail' THEN score->>'passed' IS NOT NULL ELSE false END;
  IF p->'finished' = 'true'::jsonb AND NOT supported THEN RAISE EXCEPTION 'finished result requires scoring quantities'; END IF;
  IF p->'classificationOverride' IS NOT NULL AND p->'classificationOverride' <> 'null'::jsonb THEN
    IF jsonb_typeof(p->'classificationOverride') <> 'object' OR
      p#>>'{classificationOverride,source}' IS DISTINCT FROM 'manual' OR
      coalesce(p#>>'{classificationOverride,value}','') NOT IN ('prescribed','scaled','custom','unclassified') THEN
      RAISE EXCEPTION 'invalid manual classification override';
    END IF;
    PERFORM public.require_json_text(p->'classificationOverride','reason',true);
  END IF;
  PERFORM public.require_json_text(p,'frozenFingerprint',true);
  -- Match Dart's ordered compact JSON string, not a jsonb reserialization:
  -- WorkoutResult.fromJson checks the fingerprint byte-for-byte.
  IF p->>'frozenFingerprint' IS DISTINCT FROM public.workout_fingerprint(p->'workout') THEN
    RAISE EXCEPTION 'snapshot fingerprint mismatch';
  END IF;
END $$;

-- Persist only semantically valid drafts. Invalid/incomplete editor state stays
-- local until valid. Revision checks prevent silent concurrent editor overwrite.
CREATE FUNCTION public.save_workout_draft(p_community uuid, p_title text, p_content jsonb,
  p_workout uuid DEFAULT NULL, p_expected_revision bigint DEFAULT 0) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id(); w uuid := p_workout; rev bigint;
BEGIN
  PERFORM 1 FROM public.communities WHERE id = p_community FOR UPDATE;
  IF NOT public.can_publish_workout(p_community) THEN
    RAISE EXCEPTION 'publishing role required' USING ERRCODE = '42501';
  END IF;
  PERFORM public.validate_workout_content(p_content);
  IF p_title IS DISTINCT FROM p_content->>'title' THEN
    RAISE EXCEPTION 'draft title must match workout content title';
  END IF;
  IF p_expected_revision IS NULL OR p_expected_revision < 0 THEN RAISE EXCEPTION 'invalid draft revision'; END IF;
  IF w IS NULL THEN
    INSERT INTO public.workouts(community_id, created_by) VALUES (p_community, u) RETURNING id INTO w;
  ELSE
    PERFORM 1 FROM public.workouts WHERE id = w AND community_id = p_community AND archived_at IS NULL FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'active workout not found in community'; END IF;
  END IF;
  SELECT revision INTO rev FROM public.workout_drafts WHERE workout_id = w;
  IF coalesce(rev, 0) <> p_expected_revision THEN
    RAISE EXCEPTION 'draft changed; reload before saving' USING ERRCODE = '40001';
  END IF;
  INSERT INTO public.workout_drafts(workout_id, community_id, title, content, revision, updated_by)
    VALUES (w, p_community, p_title, p_content, 1, u)
    ON CONFLICT (workout_id) DO UPDATE SET
      title = EXCLUDED.title, content = EXCLUDED.content, revision = public.workout_drafts.revision + 1,
      updated_by = u, updated_at = now()
    RETURNING revision INTO rev;
  RETURN jsonb_build_object('workout_id', w, 'revision', rev);
END $$;
CREATE FUNCTION public.archive_workout(p_community uuid, p_workout uuid, p_archived boolean DEFAULT true)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
  PERFORM public.current_user_id();
  PERFORM 1 FROM public.communities WHERE id = p_community FOR UPDATE;
  IF NOT public.can_publish_workout(p_community) THEN
    RAISE EXCEPTION 'publishing role required' USING ERRCODE = '42501';
  END IF;
  IF p_archived IS NULL THEN RAISE EXCEPTION 'archive flag is required'; END IF;
  UPDATE public.workouts SET archived_at = CASE WHEN p_archived THEN now() END
    WHERE id = p_workout AND community_id = p_community;
  IF NOT FOUND THEN RAISE EXCEPTION 'workout not found in community'; END IF;
END $$;

CREATE FUNCTION public.publish_workout(p_community uuid, p_title text, p_content jsonb,
  p_available_at timestamptz DEFAULT now(), p_workout uuid DEFAULT NULL,
  p_expected_revision bigint DEFAULT 0) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE u uuid := public.current_user_id(); w uuid := p_workout; v integer; result uuid;
  draft public.workout_drafts;
BEGIN
  PERFORM 1 FROM public.communities WHERE id = p_community FOR UPDATE;
  IF NOT public.can_publish_workout(p_community) THEN
    RAISE EXCEPTION 'publishing role required' USING ERRCODE = '42501';
  END IF;
  PERFORM public.validate_workout_content(p_content);
  IF p_content->'incomplete' = 'true'::jsonb THEN
    RAISE EXCEPTION 'incomplete workouts cannot be published';
  END IF;
  IF p_title IS DISTINCT FROM p_content->>'title' THEN
    RAISE EXCEPTION 'publication title must match workout content title';
  END IF;
  IF p_expected_revision < 0 THEN RAISE EXCEPTION 'invalid draft revision'; END IF;
  IF w IS NULL THEN
    IF coalesce(p_expected_revision, 0) <> 0 THEN
      RAISE EXCEPTION 'saved draft changed; reload before publishing' USING ERRCODE = '40001';
    END IF;
    INSERT INTO public.workouts(community_id, created_by) VALUES (p_community, u) RETURNING id INTO w;
  ELSE
    PERFORM 1 FROM public.workouts WHERE id = w AND community_id = p_community AND archived_at IS NULL FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'workout not found in community'; END IF;
    SELECT * INTO draft FROM public.workout_drafts WHERE workout_id = w;
    IF FOUND THEN
      IF p_expected_revision IS DISTINCT FROM draft.revision OR
        p_title IS DISTINCT FROM draft.title OR p_content IS DISTINCT FROM draft.content THEN
        RAISE EXCEPTION 'saved draft changed; reload before publishing' USING ERRCODE = '40001';
      END IF;
      -- Publish the saved snapshot under the same lock used by draft writers.
      p_title := draft.title;
      p_content := draft.content;
    ELSIF coalesce(p_expected_revision, 0) <> 0 THEN
      RAISE EXCEPTION 'saved draft changed; reload before publishing' USING ERRCODE = '40001';
    END IF;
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
    p_kind NOT IN ('movement','workout','session','result','profile') OR
    p_expected_revision IS NULL OR p_expected_revision < 0 OR p_deleted IS NULL OR
    p_payload IS NULL OR jsonb_typeof(p_payload) <> 'object' OR octet_length(p_payload::text) > 262144 THEN
    RAISE EXCEPTION 'invalid training mutation';
  END IF;
  SELECT * INTO settings FROM public.sync_settings WHERE user_id = u FOR UPDATE;
  IF NOT FOUND OR NOT settings.enabled THEN
    RAISE EXCEPTION 'sync is not enabled' USING ERRCODE = '42501';
  END IF;
  IF NOT p_deleted THEN
    IF p_kind = 'workout' THEN PERFORM public.validate_workout_content(p_payload);
    ELSIF p_kind = 'result' THEN PERFORM public.validate_result_content(p_payload);
    ELSIF p_kind = 'movement' THEN
      PERFORM public.validate_workout_content(jsonb_build_object('schemaVersion',1,'id','movement-validation',
        'title','Movement validation','scoring','none','movements',jsonb_build_array(p_payload),
        'sections',jsonb_build_array(jsonb_build_object('id','free','title','','format','free','prescriptions','[]'::jsonb))));
    END IF;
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
DECLARE result jsonb := '{"schemaVersion":1}'::jsonb;
  sets jsonb := '[]'; s jsonb; clean_set jsonb; clean_score jsonb := '{}'; workout jsonb := '{}';
  k text; labels jsonb;
BEGIN
  IF jsonb_typeof(p#>'{workout,scoring}') = 'string' THEN
    workout := workout || jsonb_build_object('scoring',p#>'{workout,scoring}');
  END IF;
  IF names AND jsonb_typeof(p#>'{workout,title}') = 'string' THEN
    workout := workout || jsonb_build_object('title',left(p#>>'{workout,title}',200));
  END IF;
  IF notes AND jsonb_typeof(p#>'{workout,notes}') = 'string' THEN
    workout := workout || jsonb_build_object('notes',left(p#>>'{workout,notes}',4000));
  END IF;
  IF jsonb_typeof(p->'sets') = 'array' THEN
    FOR s IN SELECT value FROM jsonb_array_elements(p->'sets') LIMIT 1000 LOOP
      clean_set := '{}';
      FOREACH k IN ARRAY ARRAY['reps','durationMs','distanceMm','calories'] LOOP
        IF jsonb_typeof(s->k) = 'number' THEN clean_set := clean_set || jsonb_build_object(k,s->k); END IF;
      END LOOP;
      IF loads AND jsonb_typeof(s->'loadGrams') = 'number' THEN
        clean_set := clean_set || jsonb_build_object('loadGrams',s->'loadGrams');
      END IF;
      FOREACH k IN ARRAY ARRAY['completed','successful','omitted'] LOOP
        IF jsonb_typeof(s->k) = 'boolean' THEN clean_set := clean_set || jsonb_build_object(k,s->k); END IF;
      END LOOP;
      IF names THEN
        SELECT value->'labels' INTO labels FROM jsonb_array_elements(p#>'{workout,movements}')
          WHERE value->>'id' = s->>'movementId';
        IF jsonb_typeof(labels) = 'object' THEN
          clean_set := clean_set || jsonb_build_object('movementLabels',labels);
        END IF;
      END IF;
      sets := sets || jsonb_build_array(clean_set);
    END LOOP;
  END IF;
  FOREACH k IN ARRAY ARRAY['timeMs','rounds','reps','distanceMm','calories'] LOOP
    IF jsonb_typeof(p->'score'->k) = 'number' THEN clean_score := clean_score || jsonb_build_object(k,p->'score'->k); END IF;
  END LOOP;
  IF loads AND jsonb_typeof(p#>'{score,loadGrams}') = 'number' THEN
    clean_score := clean_score || jsonb_build_object('loadGrams',p#>'{score,loadGrams}');
  END IF;
  IF jsonb_typeof(p#>'{score,passed}') = 'boolean' THEN
    clean_score := clean_score || jsonb_build_object('passed',p#>'{score,passed}');
  END IF;
  IF jsonb_typeof(p->'finished') = 'boolean' THEN result := result || jsonb_build_object('finished',p->'finished'); END IF;
  -- No IDs, timestamps, raw workout/prescriptions, override reasons, or frozen
  -- fingerprints: fingerprints themselves contain private prescribed loads.
  RETURN result || jsonb_build_object('workout',workout,'sets',sets,'score',clean_score);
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
  IF NOT FOUND OR e.kind <> 'result' THEN RAISE EXCEPTION 'shareable result not found'; END IF;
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
ALTER TABLE public.workout_drafts ENABLE ROW LEVEL SECURITY;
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
  public.can_publish_workout(community_id) OR (archived_at IS NULL AND
    public.has_community_role(community_id, enum_range(NULL::public.community_role))));
CREATE POLICY workout_drafts_read ON public.workout_drafts FOR SELECT TO authenticated
  USING (public.can_publish_workout(community_id));
CREATE POLICY versions_read ON public.workout_versions FOR SELECT TO authenticated USING (
  public.can_publish_workout(community_id) OR (available_at <= now() AND
    public.has_community_role(community_id, enum_range(NULL::public.community_role)) AND
    EXISTS (SELECT 1 FROM public.workouts w WHERE w.id = workout_id AND w.archived_at IS NULL)));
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
  public.invitations, public.workouts, public.workout_drafts, public.workout_versions, public.sync_settings,
  public.training_entities, public.training_conflicts, public.training_changes,
  public.mutation_receipts, public.public_snapshots, public.audit_log FROM PUBLIC, anon, authenticated;
REVOKE ALL ON SEQUENCE public.audit_log_id_seq FROM PUBLIC, anon, authenticated;
GRANT SELECT ON public.communities, public.memberships, public.workouts, public.workout_drafts,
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
  public.join_community(text), public.publish_workout(uuid,text,jsonb,timestamptz,uuid,bigint),
  public.save_workout_draft(uuid,text,jsonb,uuid,bigint), public.archive_workout(uuid,uuid,boolean),
  public.require_json_text(jsonb,text,boolean,boolean),
  public.require_json_quantity(jsonb,text,boolean,boolean), public.validate_workout_content(jsonb),
  public.workout_fingerprint(jsonb), public.validate_result_content(jsonb),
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
  public.publish_workout(uuid,text,jsonb,timestamptz,uuid,bigint), public.set_sync_enabled(boolean),
  public.save_workout_draft(uuid,text,jsonb,uuid,bigint), public.archive_workout(uuid,uuid,boolean),
  public.mutate_training(uuid,uuid,text,bigint,jsonb,boolean), public.pull_training(bigint,integer),
  public.create_public_snapshot(uuid,timestamptz,boolean,boolean,boolean),
  public.revoke_public_snapshot(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_public_snapshot(text) TO anon, authenticated;
COMMIT;
