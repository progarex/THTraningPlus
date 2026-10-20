\set ON_ERROR_STOP on
-- LOCAL, DISPOSABLE DATABASE ONLY. These are JWT/storage stubs, not production
-- replacements. Run from repository root:
-- psql -X -v ON_ERROR_STOP=1 -d backend_test -f backend/tests/run.sql
-- Then: PGDATABASE=backend_test bash backend/tests/concurrency.sh
-- Example PostgreSQL 16 setup (repository-root shell; no system/temp paths):
-- export PATH="/usr/lib/postgresql/16/bin:$PATH"
-- mkdir -p backend/.pg-local
-- initdb -D backend/.pg-local/data -A trust --no-locale
-- pg_ctl -D backend/.pg-local/data -l "$PWD/backend/.pg-local/server.log" \
--   -o "-k $PWD/backend/.pg-local -p 55437 -h 127.0.0.1" start
-- export PGHOST="$PWD/backend/.pg-local" PGPORT=55437
-- createdb backend_test
-- Run the two test commands above, then clean up:
-- pg_ctl -D backend/.pg-local/data stop -m fast
-- rm -rf backend/.pg-local
DO $$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'anon') THEN CREATE ROLE anon NOLOGIN; END IF;
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'authenticated') THEN CREATE ROLE authenticated NOLOGIN; END IF;
END $$;
CREATE SCHEMA auth;
CREATE TABLE auth.users (id uuid PRIMARY KEY, email text NOT NULL);
-- Cast the UUID explicitly, as Supabase's auth.uid() does.
CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$
  SELECT (nullif(current_setting('request.jwt.claims', true), '')::jsonb->>'sub')::uuid
$$;
CREATE FUNCTION auth.jwt() RETURNS jsonb LANGUAGE sql STABLE AS $$
  SELECT coalesce(nullif(current_setting('request.jwt.claims', true), '')::jsonb, '{}'::jsonb)
$$;
GRANT USAGE ON SCHEMA auth TO anon, authenticated;
GRANT EXECUTE ON FUNCTION auth.uid(), auth.jwt() TO anon, authenticated;
CREATE SCHEMA storage;
CREATE TABLE storage.buckets (
  id text PRIMARY KEY, name text NOT NULL, public boolean NOT NULL DEFAULT false,
  file_size_limit bigint, allowed_mime_types text[]
);
CREATE TABLE storage.objects (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  bucket_id text REFERENCES storage.buckets(id),
  name text NOT NULL,
  metadata jsonb NOT NULL DEFAULT '{}',
  UNIQUE (bucket_id, name)
);
ALTER TABLE storage.objects ENABLE ROW LEVEL SECURITY;
GRANT USAGE ON SCHEMA storage TO anon, authenticated;
-- Mimic storage's API grants; RLS, not a missing grant, must block uploads.
GRANT SELECT, INSERT, UPDATE, DELETE ON storage.objects TO anon, authenticated;
-- Mimic Supabase's generous public-schema default privileges. The migration
-- must explicitly remove these from its own tables/functions.
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON TABLES TO anon, authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON SEQUENCES TO anon, authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT EXECUTE ON FUNCTIONS TO anon, authenticated;
