-- =============================================================================
-- Monogram — Full Instagram-Grade Supabase PostgreSQL Schema & RPCs
-- Safe & idempotent: can be run on a brand-new project OR re-run to upgrade
-- an existing Monogram database without losing any accounts or posts.
-- ZERO cloud storage buckets required (Catbox primary + GoFile fallback).
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. Core Tables
CREATE TABLE IF NOT EXISTS public.users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    username TEXT NOT NULL,
    pin_hash TEXT NOT NULL,
    bio TEXT NOT NULL DEFAULT '',
    avatar_url TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT users_username_format CHECK (username ~ '^[a-z0-9_.]{3,24}$'),
    CONSTRAINT users_bio_length CHECK (char_length(bio) <= 200)
);

ALTER TABLE public.users ADD COLUMN IF NOT EXISTS avatar_url TEXT;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS is_developer BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS is_suspended BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS dev_device_id TEXT;

-- Replace global unique index with partial unique indexes so a regular user can permanently
-- own @thecreator completely separately from the hidden developer namespace.
DROP INDEX IF EXISTS public.users_username_lower_unique;
CREATE UNIQUE INDEX IF NOT EXISTS users_regular_username_lower_unique
    ON public.users (lower(username))
    WHERE NOT coalesce(is_developer, FALSE);
CREATE UNIQUE INDEX IF NOT EXISTS users_developer_username_lower_unique
    ON public.users (lower(username))
    WHERE coalesce(is_developer, FALSE);

CREATE TABLE IF NOT EXISTS public.user_sessions (
    token_hash TEXT PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    session_id UUID NOT NULL DEFAULT gen_random_uuid(),
    device_name TEXT NOT NULL DEFAULT 'Android Device',
    device_os TEXT NOT NULL DEFAULT 'Android',
    location_label TEXT NOT NULL DEFAULT 'Unknown location',
    last_active_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE public.user_sessions ADD COLUMN IF NOT EXISTS session_id UUID NOT NULL DEFAULT gen_random_uuid();
ALTER TABLE public.user_sessions ADD COLUMN IF NOT EXISTS device_name TEXT NOT NULL DEFAULT 'Android Device';
ALTER TABLE public.user_sessions ADD COLUMN IF NOT EXISTS device_os TEXT NOT NULL DEFAULT 'Android';
ALTER TABLE public.user_sessions ADD COLUMN IF NOT EXISTS location_label TEXT NOT NULL DEFAULT 'Unknown location';
ALTER TABLE public.user_sessions ADD COLUMN IF NOT EXISTS last_active_at TIMESTAMPTZ NOT NULL DEFAULT now();

CREATE INDEX IF NOT EXISTS user_sessions_user_id_idx
    ON public.user_sessions (user_id);
CREATE UNIQUE INDEX IF NOT EXISTS user_sessions_session_id_idx
    ON public.user_sessions (session_id);

CREATE TABLE IF NOT EXISTS public.posts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    username TEXT NOT NULL,
    media_type TEXT NOT NULL CHECK (media_type IN ('image', 'video')),
    media_url TEXT NOT NULL CHECK (media_url ~ '^https://'),
    thumbnail_url TEXT CHECK (thumbnail_url IS NULL OR thumbnail_url ~ '^https://'),
    duration_ms BIGINT NOT NULL DEFAULT 0 CHECK (duration_ms >= 0 AND duration_ms <= 65000),
    aspect_ratio REAL NOT NULL DEFAULT 1.0 CHECK (aspect_ratio > 0.2 AND aspect_ratio < 5.0),
    caption TEXT NOT NULL DEFAULT '' CHECK (char_length(caption) <= 1000),
    location TEXT NOT NULL DEFAULT '' CHECK (char_length(location) <= 80),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE public.posts ADD COLUMN IF NOT EXISTS location TEXT NOT NULL DEFAULT '';

CREATE INDEX IF NOT EXISTS posts_created_at_idx ON public.posts (created_at DESC);
CREATE INDEX IF NOT EXISTS posts_user_id_idx ON public.posts (user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS public.likes (
    post_id UUID NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (post_id, user_id)
);

CREATE INDEX IF NOT EXISTS likes_post_id_idx ON public.likes (post_id);

CREATE TABLE IF NOT EXISTS public.comments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    post_id UUID NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    username TEXT NOT NULL,
    body TEXT NOT NULL CHECK (char_length(trim(body)) BETWEEN 1 AND 500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS comments_post_id_idx ON public.comments (post_id, created_at ASC);

CREATE TABLE IF NOT EXISTS public.saved_posts (
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    post_id UUID NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, post_id)
);

CREATE INDEX IF NOT EXISTS saved_posts_user_idx ON public.saved_posts (user_id, created_at DESC);

CREATE TABLE IF NOT EXISTS public.stories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    username TEXT NOT NULL,
    media_type TEXT NOT NULL CHECK (media_type IN ('image', 'video')),
    media_url TEXT NOT NULL CHECK (media_url ~ '^https://'),
    thumbnail_url TEXT CHECK (thumbnail_url IS NULL OR thumbnail_url ~ '^https://'),
    duration_ms BIGINT NOT NULL DEFAULT 5000 CHECK (duration_ms >= 0 AND duration_ms <= 65000),
    caption TEXT NOT NULL DEFAULT '' CHECK (char_length(caption) <= 200),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT (now() + interval '24 hours')
);

CREATE INDEX IF NOT EXISTS stories_expires_idx ON public.stories (expires_at DESC, created_at ASC);

CREATE TABLE IF NOT EXISTS public.story_views (
    story_id UUID NOT NULL REFERENCES public.stories(id) ON DELETE CASCADE,
    viewer_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    viewed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (story_id, viewer_id)
);

CREATE TABLE IF NOT EXISTS public.direct_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    recipient_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    body TEXT NOT NULL DEFAULT '' CHECK (char_length(body) <= 1000),
    shared_post_id UUID REFERENCES public.posts(id) ON DELETE SET NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT dm_no_self CHECK (sender_id <> recipient_id)
);

CREATE INDEX IF NOT EXISTS dm_participants_idx
    ON public.direct_messages (sender_id, recipient_id, created_at DESC);
CREATE INDEX IF NOT EXISTS dm_recipient_unread_idx
    ON public.direct_messages (recipient_id, is_read, created_at DESC);

CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    actor_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    actor_username TEXT NOT NULL,
    type TEXT NOT NULL CHECK (type IN ('like', 'comment', 'follow')),
    post_id UUID REFERENCES public.posts(id) ON DELETE CASCADE,
    message TEXT NOT NULL DEFAULT '',
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS notifications_recipient_idx
    ON public.notifications (recipient_id, created_at DESC);

CREATE TABLE IF NOT EXISTS public.follows (
    follower_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    following_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (follower_id, following_id),
    CONSTRAINT follows_no_self CHECK (follower_id <> following_id)
);

CREATE INDEX IF NOT EXISTS follows_following_idx ON public.follows (following_id);

CREATE TABLE IF NOT EXISTS public.blocks (
    blocker_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    blocked_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (blocker_id, blocked_id),
    CONSTRAINT blocks_no_self CHECK (blocker_id <> blocked_id)
);

CREATE TABLE IF NOT EXISTS public.reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    target_post_id UUID REFERENCES public.posts(id) ON DELETE CASCADE,
    target_user_id UUID REFERENCES public.users(id) ON DELETE CASCADE,
    reason TEXT NOT NULL CHECK (char_length(trim(reason)) BETWEEN 2 AND 300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 1b. Idempotent column migrations for previously created tables
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS bio TEXT NOT NULL DEFAULT '';
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS avatar_url TEXT;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS is_private BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS is_developer BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS is_suspended BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS dev_device_id TEXT;
ALTER TABLE public.posts ADD COLUMN IF NOT EXISTS thumbnail_url TEXT;
ALTER TABLE public.posts ADD COLUMN IF NOT EXISTS location TEXT DEFAULT '';
ALTER TABLE public.posts ADD COLUMN IF NOT EXISTS duration_ms BIGINT DEFAULT 0;
ALTER TABLE public.posts ADD COLUMN IF NOT EXISTS aspect_ratio REAL DEFAULT 1.0;
ALTER TABLE public.posts ADD COLUMN IF NOT EXISTS is_archived BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.posts ADD COLUMN IF NOT EXISTS is_private BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.posts ADD COLUMN IF NOT EXISTS media_items JSONB NOT NULL DEFAULT '[]'::jsonb;
ALTER TABLE public.stories ADD COLUMN IF NOT EXISTS is_close_friends BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.stories ADD COLUMN IF NOT EXISTS is_private BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.direct_messages ADD COLUMN IF NOT EXISTS shared_post_id UUID REFERENCES public.posts(id) ON DELETE SET NULL;
ALTER TABLE public.direct_messages ADD COLUMN IF NOT EXISTS message_type TEXT NOT NULL DEFAULT 'text';
ALTER TABLE public.direct_messages ADD COLUMN IF NOT EXISTS media_url TEXT;
ALTER TABLE public.direct_messages ADD COLUMN IF NOT EXISTS audio_duration_ms BIGINT NOT NULL DEFAULT 0;
ALTER TABLE public.direct_messages ADD COLUMN IF NOT EXISTS reply_to_id UUID REFERENCES public.direct_messages(id) ON DELETE SET NULL;
ALTER TABLE public.direct_messages ADD COLUMN IF NOT EXISTS reaction TEXT;
ALTER TABLE public.direct_messages ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE public.notifications ADD COLUMN IF NOT EXISTS post_preview_url TEXT;
ALTER TABLE public.notifications ADD COLUMN IF NOT EXISTS actor_avatar_url TEXT;
ALTER TABLE public.notifications DROP CONSTRAINT IF EXISTS notifications_type_check;
ALTER TABLE public.notifications ADD CONSTRAINT notifications_type_check CHECK (type IN ('like', 'comment', 'follow', 'follow_request'));

-- 1c. Wave 1 Tables: 24-Hour Inbox Notes, Follow Requests, Close Friends
CREATE TABLE IF NOT EXISTS public.user_notes (
    user_id UUID PRIMARY KEY REFERENCES public.users(id) ON DELETE CASCADE,
    body TEXT NOT NULL CHECK (char_length(trim(body)) BETWEEN 1 AND 60),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT (now() + interval '24 hours')
);

CREATE TABLE IF NOT EXISTS public.follow_requests (
    requester_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    target_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (requester_id, target_id),
    CONSTRAINT follow_requests_no_self CHECK (requester_id <> target_id)
);

CREATE TABLE IF NOT EXISTS public.close_friends (
    owner_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    friend_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (owner_id, friend_id),
    CONSTRAINT close_friends_no_self CHECK (owner_id <> friend_id)
);

-- 2. Public Profile View (Never exposes pin_hash or hidden developer accounts)
-- DROP VIEW first to prevent PostgreSQL error 42P16 when adding or reordering columns
DROP VIEW IF EXISTS public.public_profiles CASCADE;
CREATE VIEW public.public_profiles AS
SELECT id, username, bio, avatar_url, is_private, coalesce(is_suspended, FALSE) AS is_suspended, created_at
FROM public.users
WHERE NOT coalesce(is_developer, FALSE);

-- 2b. Storage Bucket for Monogram Media (Photos, Videos, Voice Notes, Avatars)
-- Idempotently provision public 'media' bucket in Supabase Storage with RLS policies
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'media',
    'media',
    true,
    52428800,
    ARRAY['image/jpeg', 'image/png', 'image/webp', 'image/gif', 'video/mp4', 'video/quicktime', 'audio/mp4', 'audio/m4a', 'audio/aac', 'audio/mpeg', 'audio/ogg']
)
ON CONFLICT (id) DO UPDATE SET
    public = true,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS "Public Read Media" ON storage.objects;
CREATE POLICY "Public Read Media" ON storage.objects
FOR SELECT USING (bucket_id = 'media');

DROP POLICY IF EXISTS "Public Upload Media" ON storage.objects;
CREATE POLICY "Public Upload Media" ON storage.objects
FOR INSERT WITH CHECK (bucket_id = 'media');

DROP POLICY IF EXISTS "Public Update Media" ON storage.objects;
CREATE POLICY "Public Update Media" ON storage.objects
FOR UPDATE USING (bucket_id = 'media');

DROP POLICY IF EXISTS "Public Delete Media" ON storage.objects;
CREATE POLICY "Public Delete Media" ON storage.objects
FOR DELETE USING (bucket_id = 'media');

-- 3. Row Level Security
ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.posts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.likes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.comments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.saved_posts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.story_views ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.direct_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.follows ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.blocks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_notes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.follow_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.close_friends ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Public read posts" ON public.posts;
CREATE POLICY "Public read posts" ON public.posts FOR SELECT USING (NOT is_archived AND NOT is_private);

DROP POLICY IF EXISTS "Public read likes" ON public.likes;
CREATE POLICY "Public read likes" ON public.likes FOR SELECT USING (true);

DROP POLICY IF EXISTS "Public read comments" ON public.comments;
CREATE POLICY "Public read comments" ON public.comments FOR SELECT USING (true);

DROP POLICY IF EXISTS "Public read follows" ON public.follows;
CREATE POLICY "Public read follows" ON public.follows FOR SELECT USING (true);

DROP POLICY IF EXISTS "Public read active stories" ON public.stories;
CREATE POLICY "Public read active stories" ON public.stories FOR SELECT USING (expires_at > now() AND NOT is_close_friends AND NOT is_private);

REVOKE ALL ON public.users FROM anon, authenticated;
REVOKE ALL ON public.user_sessions FROM anon, authenticated;
REVOKE ALL ON public.saved_posts FROM anon, authenticated;
REVOKE ALL ON public.story_views FROM anon, authenticated;
REVOKE ALL ON public.direct_messages FROM anon, authenticated;
REVOKE ALL ON public.notifications FROM anon, authenticated;
REVOKE ALL ON public.blocks FROM anon, authenticated;
REVOKE ALL ON public.reports FROM anon, authenticated;
REVOKE ALL ON public.user_notes FROM anon, authenticated;
REVOKE ALL ON public.follow_requests FROM anon, authenticated;
REVOKE ALL ON public.close_friends FROM anon, authenticated;

GRANT SELECT ON public.public_profiles TO anon, authenticated;
GRANT SELECT ON public.posts, public.likes, public.comments, public.follows, public.stories TO anon, authenticated;

-- 4. Helper: Resolve authenticated user from session token
CREATE OR REPLACE FUNCTION public._resolve_session_user(p_session_token TEXT)
RETURNS public.users
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_token_hash TEXT;
    v_user public.users;
BEGIN
    IF p_session_token IS NULL OR length(p_session_token) < 32 THEN
        RAISE EXCEPTION 'UNAUTHORIZED: Invalid session token.' USING ERRCODE = '28000';
    END IF;

    v_token_hash := encode(digest(p_session_token, 'sha256'), 'hex');

    SELECT u.* INTO v_user
    FROM public.user_sessions s
    JOIN public.users u ON u.id = s.user_id
    WHERE s.token_hash = v_token_hash;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'UNAUTHORIZED: Session expired. Please log in again.' USING ERRCODE = '28000';
    END IF;

    IF coalesce(v_user.is_suspended, FALSE) AND NOT coalesce(v_user.is_developer, FALSE) THEN
        RAISE EXCEPTION 'ACCOUNT_SUSPENDED: This account has been suspended.' USING ERRCODE = '28000';
    END IF;

    UPDATE public.user_sessions
    SET last_active_at = now()
    WHERE token_hash = v_token_hash;

    RETURN v_user;
END;
$$;

-- 5. Auth RPCs (Claim Username, Log In, Log Out, Connected Devices, Change PIN)
DROP FUNCTION IF EXISTS public.claim_username(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.claim_username(TEXT, TEXT, TEXT, TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.claim_username(
    p_username TEXT,
    p_pin_digest TEXT,
    p_device_name TEXT DEFAULT 'Android Device',
    p_device_os TEXT DEFAULT 'Android',
    p_location_label TEXT DEFAULT 'Unknown location'
)
RETURNS TABLE(id UUID, username TEXT, bio TEXT, avatar_url TEXT, session_token TEXT, created_at TIMESTAMPTZ)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_clean_username TEXT := lower(trim(coalesce(p_username, '')));
    v_clean_device TEXT := left(coalesce(NULLIF(trim(p_device_name), ''), 'Android Device'), 80);
    v_clean_os TEXT := left(coalesce(NULLIF(trim(p_device_os), ''), 'Android'), 40);
    v_clean_location TEXT := left(coalesce(NULLIF(trim(p_location_label), ''), 'Unknown location'), 100);
    v_user public.users;
    v_raw_token TEXT;
    v_token_hash TEXT;
BEGIN
    IF v_clean_username !~ '^[a-z0-9_.]{3,24}$' THEN
        RAISE EXCEPTION 'INVALID_USERNAME: Use 3-24 letters, numbers, underscores, or periods.';
    END IF;

    IF p_pin_digest IS NULL OR length(p_pin_digest) < 32 THEN
        RAISE EXCEPTION 'INVALID_PIN: Secret PIN must be 4 to 6 digits.';
    END IF;

    IF EXISTS (
        SELECT 1 FROM public.users u
        WHERE lower(u.username) = v_clean_username
          AND NOT coalesce(u.is_developer, FALSE)
    ) THEN
        RAISE EXCEPTION 'USERNAME_TAKEN: This username is permanently taken.' USING ERRCODE = '23505';
    END IF;

    INSERT INTO public.users (username, pin_hash, is_developer)
    VALUES (v_clean_username, crypt(p_pin_digest, gen_salt('bf', 10)), FALSE)
    RETURNING * INTO v_user;

    v_raw_token := encode(gen_random_bytes(32), 'hex');
    v_token_hash := encode(digest(v_raw_token, 'sha256'), 'hex');

    INSERT INTO public.user_sessions (token_hash, user_id, device_name, device_os, location_label, last_active_at)
    VALUES (v_token_hash, v_user.id, v_clean_device, v_clean_os, v_clean_location, now());

    RETURN QUERY SELECT v_user.id, v_user.username, v_user.bio, v_user.avatar_url, v_raw_token, v_user.created_at;
END;
$$;

DROP FUNCTION IF EXISTS public.login_username(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.login_username(TEXT, TEXT, TEXT, TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.login_username(
    p_username TEXT,
    p_pin_digest TEXT,
    p_device_name TEXT DEFAULT 'Android Device',
    p_device_os TEXT DEFAULT 'Android',
    p_location_label TEXT DEFAULT 'Unknown location'
)
RETURNS TABLE(id UUID, username TEXT, bio TEXT, avatar_url TEXT, session_token TEXT, created_at TIMESTAMPTZ)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_clean_username TEXT := lower(trim(coalesce(p_username, '')));
    v_clean_device TEXT := left(coalesce(NULLIF(trim(p_device_name), ''), 'Android Device'), 80);
    v_clean_os TEXT := left(coalesce(NULLIF(trim(p_device_os), ''), 'Android'), 40);
    v_clean_location TEXT := left(coalesce(NULLIF(trim(p_location_label), ''), 'Unknown location'), 100);
    v_user public.users;
    v_raw_token TEXT;
    v_token_hash TEXT;
BEGIN
    SELECT * INTO v_user
    FROM public.users u
    WHERE lower(u.username) = v_clean_username
      AND NOT coalesce(u.is_developer, FALSE);

    IF NOT FOUND OR v_user.pin_hash <> crypt(coalesce(p_pin_digest, ''), v_user.pin_hash) THEN
        RAISE EXCEPTION 'INVALID_CREDENTIALS: Incorrect username or password.' USING ERRCODE = '28P01';
    END IF;

    IF coalesce(v_user.is_suspended, FALSE) THEN
        RAISE EXCEPTION 'ACCOUNT_SUSPENDED: This account has been suspended.' USING ERRCODE = '28000';
    END IF;

    v_raw_token := encode(gen_random_bytes(32), 'hex');
    v_token_hash := encode(digest(v_raw_token, 'sha256'), 'hex');

    INSERT INTO public.user_sessions (token_hash, user_id, device_name, device_os, location_label, last_active_at)
    VALUES (v_token_hash, v_user.id, v_clean_device, v_clean_os, v_clean_location, now());

    RETURN QUERY SELECT v_user.id, v_user.username, v_user.bio, v_user.avatar_url, v_raw_token, v_user.created_at;
END;
$$;

CREATE OR REPLACE FUNCTION public.logout_session(p_session_token TEXT)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
BEGIN
    IF p_session_token IS NOT NULL AND length(p_session_token) >= 32 THEN
        DELETE FROM public.user_sessions
        WHERE token_hash = encode(digest(p_session_token, 'sha256'), 'hex');
    END IF;
END;
$$;

CREATE OR REPLACE FUNCTION public.register_session_device(
    p_session_token TEXT,
    p_device_name TEXT,
    p_device_os TEXT,
    p_location_label TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_token_hash TEXT := encode(digest(p_session_token, 'sha256'), 'hex');
    v_clean_device TEXT := left(coalesce(NULLIF(trim(p_device_name), ''), 'Android Device'), 80);
    v_clean_os TEXT := left(coalesce(NULLIF(trim(p_device_os), ''), 'Android'), 40);
    v_clean_location TEXT := left(coalesce(NULLIF(trim(p_location_label), ''), 'Unknown location'), 100);
BEGIN
    UPDATE public.user_sessions s
    SET device_name = v_clean_device,
        device_os = v_clean_os,
        location_label = v_clean_location,
        last_active_at = now()
    WHERE s.token_hash = v_token_hash
      AND s.user_id = v_user.id;
    RETURN FOUND;
END;
$$;

DROP FUNCTION IF EXISTS public.get_connected_devices(TEXT);
CREATE OR REPLACE FUNCTION public.get_connected_devices(p_session_token TEXT)
RETURNS TABLE(
    session_id UUID,
    device_name TEXT,
    device_os TEXT,
    location_label TEXT,
    created_at TIMESTAMPTZ,
    last_active_at TIMESTAMPTZ,
    is_current BOOLEAN
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_current_hash TEXT := encode(digest(p_session_token, 'sha256'), 'hex');
BEGIN
    RETURN QUERY
    SELECT
        s.session_id,
        coalesce(NULLIF(trim(s.device_name), ''), 'Android Device') AS device_name,
        coalesce(NULLIF(trim(s.device_os), ''), 'Android') AS device_os,
        coalesce(NULLIF(trim(s.location_label), ''), 'Unknown location') AS location_label,
        s.created_at,
        coalesce(s.last_active_at, s.created_at) AS last_active_at,
        (s.token_hash = v_current_hash) AS is_current
    FROM public.user_sessions s
    WHERE s.user_id = v_user.id
    ORDER BY (s.token_hash = v_current_hash) DESC, coalesce(s.last_active_at, s.created_at) DESC;
END;
$$;

CREATE OR REPLACE FUNCTION public.revoke_user_session(p_session_token TEXT, p_session_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    DELETE FROM public.user_sessions s
    WHERE s.session_id = p_session_id
      AND s.user_id = v_user.id;
    RETURN FOUND;
END;
$$;

CREATE OR REPLACE FUNCTION public.revoke_other_sessions(p_session_token TEXT)
RETURNS INT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_current_hash TEXT := encode(digest(p_session_token, 'sha256'), 'hex');
    v_deleted INT := 0;
BEGIN
    DELETE FROM public.user_sessions s
    WHERE s.user_id = v_user.id
      AND s.token_hash <> v_current_hash;
    GET DIAGNOSTICS v_deleted = ROW_COUNT;
    RETURN v_deleted;
END;
$$;

CREATE OR REPLACE FUNCTION public.change_own_pin(p_session_token TEXT, p_new_pin_digest TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF p_new_pin_digest IS NULL OR length(p_new_pin_digest) < 32 THEN
        RAISE EXCEPTION 'INVALID_PIN: Secret PIN must be 4 to 6 digits.';
    END IF;
    UPDATE public.users
    SET pin_hash = crypt(p_new_pin_digest, gen_salt('bf', 10))
    WHERE id = v_user.id;
    RETURN FOUND;
END;
$$;

DROP FUNCTION IF EXISTS public.delete_own_account(TEXT);
CREATE OR REPLACE FUNCTION public.delete_own_account(p_session_token TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_deleted INT;
BEGIN
    IF coalesce(v_user.is_developer, FALSE) THEN
        RAISE EXCEPTION 'FORBIDDEN: Developer vault account cannot be deleted from settings.';
    END IF;

    DELETE FROM public.dm_realtime_signals
    WHERE sender_id = v_user.id OR recipient_id = v_user.id;

    DELETE FROM public.users
    WHERE id = v_user.id
      AND NOT coalesce(is_developer, FALSE);
    GET DIAGNOSTICS v_deleted = ROW_COUNT;
    RETURN v_deleted > 0;
END;
$$;

-- 6. Profile Updates (Bio & Avatar URL)
CREATE OR REPLACE FUNCTION public.update_own_bio(p_session_token TEXT, p_bio TEXT)
RETURNS TEXT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean_bio TEXT := left(trim(coalesce(p_bio, '')), 200);
BEGIN
    UPDATE public.users SET bio = v_clean_bio WHERE id = v_user.id;
    RETURN v_clean_bio;
END;
$$;

CREATE OR REPLACE FUNCTION public.update_own_avatar(p_session_token TEXT, p_avatar_url TEXT)
RETURNS TEXT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean_url TEXT := NULLIF(trim(coalesce(p_avatar_url, '')), '');
BEGIN
    IF v_clean_url IS NOT NULL AND v_clean_url !~ '^https://' THEN
        RAISE EXCEPTION 'INVALID_URL: Avatar URL must start with https://';
    END IF;
    UPDATE public.users SET avatar_url = v_clean_url WHERE id = v_user.id;
    RETURN coalesce(v_clean_url, '');
END;
$$;

CREATE OR REPLACE FUNCTION public.update_own_username(p_session_token TEXT, p_username TEXT)
RETURNS TEXT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean TEXT := lower(trim(coalesce(p_username, '')));
BEGIN
    IF length(v_clean) < 3 OR length(v_clean) > 24 OR v_clean !~ '^[a-z0-9_.]+$' THEN
        RAISE EXCEPTION 'INVALID_USERNAME: Use 3-24 letters, numbers, underscores, or periods only.';
    END IF;
    IF coalesce(v_user.is_developer, FALSE) THEN
        RAISE EXCEPTION 'FORBIDDEN: Developer handle cannot be renamed.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM public.users
        WHERE lower(username) = v_clean
          AND id <> v_user.id
          AND NOT coalesce(is_developer, FALSE)
    ) THEN
        RAISE EXCEPTION 'USERNAME_TAKEN: This username is permanently taken.';
    END IF;
    UPDATE public.users SET username = v_clean WHERE id = v_user.id;
    UPDATE public.posts SET username = v_clean WHERE user_id = v_user.id;
    UPDATE public.stories SET username = v_clean WHERE user_id = v_user.id;
    UPDATE public.comments SET username = v_clean WHERE user_id = v_user.id;
    UPDATE public.notifications SET actor_username = v_clean WHERE actor_id = v_user.id;
    RETURN v_clean;
END;
$$;

-- 7. Posts (Create, Edit Caption/Location, Delete)
DROP FUNCTION IF EXISTS public.create_user_post(TEXT, TEXT, TEXT, TEXT, BIGINT, REAL, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.create_user_post(TEXT, TEXT, TEXT, TEXT, BIGINT, REAL, TEXT, TEXT, BOOLEAN);
DROP FUNCTION IF EXISTS public.create_user_post(TEXT, TEXT, TEXT, TEXT, BIGINT, REAL, TEXT, TEXT, BOOLEAN, JSONB);
CREATE OR REPLACE FUNCTION public.create_user_post(
    p_session_token TEXT,
    p_media_type TEXT,
    p_media_url TEXT,
    p_thumbnail_url TEXT DEFAULT NULL,
    p_duration_ms BIGINT DEFAULT 0,
    p_aspect_ratio REAL DEFAULT 1.0,
    p_caption TEXT DEFAULT '',
    p_location TEXT DEFAULT '',
    p_is_private BOOLEAN DEFAULT FALSE,
    p_media_items JSONB DEFAULT '[]'::jsonb
)
RETURNS public.posts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_post public.posts;
    v_items JSONB := CASE
        WHEN p_media_items IS NOT NULL AND jsonb_typeof(p_media_items) = 'array' THEN p_media_items
        ELSE '[]'::jsonb
    END;
BEGIN
    INSERT INTO public.posts (user_id, username, media_type, media_url, thumbnail_url, duration_ms, aspect_ratio, caption, location, is_private, media_items)
    VALUES (
        v_user.id,
        v_user.username,
        p_media_type,
        p_media_url,
        NULLIF(trim(coalesce(p_thumbnail_url, '')), ''),
        GREATEST(0, LEAST(coalesce(p_duration_ms, 0), 65000)),
        GREATEST(0.4, LEAST(coalesce(p_aspect_ratio, 1.0), 2.5)),
        left(trim(coalesce(p_caption, '')), 1000),
        left(trim(coalesce(p_location, '')), 80),
        coalesce(p_is_private, FALSE),
        v_items
    )
    RETURNING * INTO v_post;

    RETURN v_post;
END;
$$;

CREATE OR REPLACE FUNCTION public.update_own_post(
    p_session_token TEXT,
    p_post_id UUID,
    p_caption TEXT,
    p_location TEXT DEFAULT ''
)
RETURNS public.posts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_post public.posts;
BEGIN
    UPDATE public.posts
    SET caption = left(trim(coalesce(p_caption, '')), 1000),
        location = left(trim(coalesce(p_location, '')), 80)
    WHERE id = p_post_id AND user_id = v_user.id
    RETURNING * INTO v_post;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'NOT_FOUND: Post not found or not owned by you.';
    END IF;
    RETURN v_post;
END;
$$;

CREATE OR REPLACE FUNCTION public.delete_own_post(p_session_token TEXT, p_post_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_deleted INT;
BEGIN
    DELETE FROM public.posts
    WHERE id = p_post_id
      AND (user_id = v_user.id OR coalesce(v_user.is_developer, FALSE));
    GET DIAGNOSTICS v_deleted = ROW_COUNT;
    RETURN v_deleted > 0;
END;
$$;

-- 8. Likes, Comments, Bookmarks (With automatic Activity Notifications)
CREATE OR REPLACE FUNCTION public.toggle_post_like(p_session_token TEXT, p_post_id UUID)
RETURNS TABLE(is_liked BOOLEAN, like_count BIGINT)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_post_owner UUID;
    v_liked BOOLEAN;
    v_count BIGINT;
BEGIN
    SELECT user_id INTO v_post_owner FROM public.posts WHERE id = p_post_id;

    IF EXISTS (SELECT 1 FROM public.likes WHERE post_id = p_post_id AND user_id = v_user.id) THEN
        DELETE FROM public.likes WHERE post_id = p_post_id AND user_id = v_user.id;
        v_liked := FALSE;
    ELSE
        INSERT INTO public.likes (post_id, user_id) VALUES (p_post_id, v_user.id) ON CONFLICT DO NOTHING;
        v_liked := TRUE;
        IF v_post_owner IS NOT NULL AND v_post_owner <> v_user.id THEN
            INSERT INTO public.notifications (recipient_id, actor_id, actor_username, type, post_id, message)
            VALUES (v_post_owner, v_user.id, v_user.username, 'like', p_post_id, 'liked your post');
        END IF;
    END IF;

    SELECT count(*) INTO v_count FROM public.likes WHERE post_id = p_post_id;
    RETURN QUERY SELECT v_liked, v_count;
END;
$$;

CREATE OR REPLACE FUNCTION public.add_post_comment(p_session_token TEXT, p_post_id UUID, p_body TEXT)
RETURNS public.comments
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean_body TEXT := left(trim(coalesce(p_body, '')), 500);
    v_post_owner UUID;
    v_comment public.comments;
BEGIN
    IF char_length(v_clean_body) = 0 THEN
        RAISE EXCEPTION 'EMPTY_COMMENT: Comment cannot be empty.';
    END IF;

    SELECT user_id INTO v_post_owner FROM public.posts WHERE id = p_post_id;

    INSERT INTO public.comments (post_id, user_id, username, body)
    VALUES (p_post_id, v_user.id, v_user.username, v_clean_body)
    RETURNING * INTO v_comment;

    IF v_post_owner IS NOT NULL AND v_post_owner <> v_user.id THEN
        INSERT INTO public.notifications (recipient_id, actor_id, actor_username, type, post_id, message)
        VALUES (v_post_owner, v_user.id, v_user.username, 'comment', p_post_id, 'commented: ' || left(v_clean_body, 60));
    END IF;

    RETURN v_comment;
END;
$$;

CREATE OR REPLACE FUNCTION public.delete_own_comment(p_session_token TEXT, p_comment_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_deleted INT;
BEGIN
    DELETE FROM public.comments
    WHERE id = p_comment_id
      AND (user_id = v_user.id OR coalesce(v_user.is_developer, FALSE));
    GET DIAGNOSTICS v_deleted = ROW_COUNT;
    RETURN v_deleted > 0;
END;
$$;

CREATE OR REPLACE FUNCTION public.toggle_save_post(p_session_token TEXT, p_post_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF EXISTS (SELECT 1 FROM public.saved_posts WHERE user_id = v_user.id AND post_id = p_post_id) THEN
        DELETE FROM public.saved_posts WHERE user_id = v_user.id AND post_id = p_post_id;
        RETURN FALSE;
    ELSE
        INSERT INTO public.saved_posts (user_id, post_id) VALUES (v_user.id, p_post_id) ON CONFLICT DO NOTHING;
        RETURN TRUE;
    END IF;
END;
$$;

CREATE OR REPLACE FUNCTION public.get_my_saved_post_ids(p_session_token TEXT)
RETURNS TABLE(post_id UUID, created_at TIMESTAMPTZ)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT sp.post_id, sp.created_at
    FROM public.saved_posts sp
    WHERE sp.user_id = v_user.id
    ORDER BY sp.created_at DESC;
END;
$$;

-- 9. 24-Hour Stories (Create, List Active with Close Friends & Privacy Filtering, Mark Viewed, Delete)
DROP FUNCTION IF EXISTS public.create_story(TEXT, TEXT, TEXT, TEXT, BIGINT, TEXT);
DROP FUNCTION IF EXISTS public.create_story(TEXT, TEXT, TEXT, TEXT, BIGINT, TEXT, BOOLEAN);
DROP FUNCTION IF EXISTS public.create_story(TEXT, TEXT, TEXT, TEXT, BIGINT, TEXT, BOOLEAN, BOOLEAN);
CREATE OR REPLACE FUNCTION public.create_story(
    p_session_token TEXT,
    p_media_type TEXT,
    p_media_url TEXT,
    p_thumbnail_url TEXT DEFAULT NULL,
    p_duration_ms BIGINT DEFAULT 5000,
    p_caption TEXT DEFAULT '',
    p_is_close_friends BOOLEAN DEFAULT FALSE,
    p_is_private BOOLEAN DEFAULT FALSE
)
RETURNS public.stories
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_story public.stories;
    v_private BOOLEAN := coalesce(p_is_private, FALSE);
BEGIN
    INSERT INTO public.stories (user_id, username, media_type, media_url, thumbnail_url, duration_ms, caption, is_close_friends, is_private, expires_at)
    VALUES (
        v_user.id,
        v_user.username,
        p_media_type,
        p_media_url,
        NULLIF(trim(coalesce(p_thumbnail_url, '')), ''),
        GREATEST(1000, LEAST(coalesce(p_duration_ms, 5000), 65000)),
        left(trim(coalesce(p_caption, '')), 200),
        CASE WHEN v_private THEN FALSE ELSE coalesce(p_is_close_friends, FALSE) END,
        v_private,
        now() + interval '24 hours'
    )
    RETURNING * INTO v_story;

    RETURN v_story;
END;
$$;

DROP FUNCTION IF EXISTS public.get_active_stories(TEXT);
CREATE OR REPLACE FUNCTION public.get_active_stories(p_session_token TEXT)
RETURNS TABLE(
    id UUID,
    user_id UUID,
    username TEXT,
    avatar_url TEXT,
    media_type TEXT,
    media_url TEXT,
    thumbnail_url TEXT,
    duration_ms BIGINT,
    caption TEXT,
    created_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ,
    is_viewed BOOLEAN,
    view_count BIGINT,
    is_close_friends BOOLEAN,
    is_private BOOLEAN
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT
        s.id,
        s.user_id,
        u.username,
        u.avatar_url,
        s.media_type,
        s.media_url,
        s.thumbnail_url,
        s.duration_ms,
        s.caption,
        s.created_at,
        s.expires_at,
        EXISTS (
            SELECT 1 FROM public.story_views sv
            WHERE sv.story_id = s.id AND sv.viewer_id = v_user.id
        ) AS is_viewed,
        (SELECT count(*) FROM public.story_views sv WHERE sv.story_id = s.id) AS view_count,
        coalesce(s.is_close_friends, FALSE) AS is_close_friends,
        coalesce(s.is_private, FALSE) AS is_private
    FROM public.stories s
    JOIN public.users u ON u.id = s.user_id
    WHERE s.expires_at > now()
      AND (
          coalesce(v_user.is_developer, FALSE)
          OR (
              NOT coalesce(u.is_developer, FALSE)
              AND NOT coalesce(u.is_suspended, FALSE)
              AND (s.user_id = v_user.id OR NOT coalesce(s.is_private, FALSE))
              AND NOT EXISTS (
                  SELECT 1 FROM public.blocks b
                  WHERE b.blocker_id = v_user.id AND b.blocked_id = s.user_id
              )
              AND (
                  s.user_id = v_user.id
                  OR NOT coalesce(u.is_private, FALSE)
                  OR EXISTS (
                      SELECT 1 FROM public.follows f
                      WHERE f.follower_id = v_user.id AND f.following_id = s.user_id
                  )
              )
              AND (
                  NOT coalesce(s.is_close_friends, FALSE)
                  OR s.user_id = v_user.id
                  OR EXISTS (
                      SELECT 1 FROM public.close_friends cf
                      WHERE cf.owner_id = s.user_id AND cf.friend_id = v_user.id
                  )
              )
          )
      )
    ORDER BY (s.user_id = v_user.id) DESC, s.created_at ASC;
END;
$$;

CREATE OR REPLACE FUNCTION public.mark_story_viewed(p_session_token TEXT, p_story_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    -- Developer views remain completely stealth with zero viewer footprint
    IF coalesce(v_user.is_developer, FALSE) THEN
        RETURN TRUE;
    END IF;
    INSERT INTO public.story_views (story_id, viewer_id)
    VALUES (p_story_id, v_user.id)
    ON CONFLICT DO NOTHING;
    RETURN TRUE;
END;
$$;

CREATE OR REPLACE FUNCTION public.delete_own_story(p_session_token TEXT, p_story_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_deleted INT;
BEGIN
    DELETE FROM public.stories
    WHERE id = p_story_id
      AND (user_id = v_user.id OR coalesce(v_user.is_developer, FALSE));
    GET DIAGNOSTICS v_deleted = ROW_COUNT;
    RETURN v_deleted > 0;
END;
$$;

-- 10. Rich Direct Messages (Text, Photo, Voice Note, Replies, Reactions, Unsend, 24h Inbox Notes)
DROP FUNCTION IF EXISTS public.send_direct_message(TEXT, UUID, TEXT, UUID);
DROP FUNCTION IF EXISTS public.send_direct_message(TEXT, UUID, TEXT, UUID, TEXT, TEXT, BIGINT, UUID);
CREATE OR REPLACE FUNCTION public.send_direct_message(
    p_session_token TEXT,
    p_recipient_id UUID,
    p_body TEXT DEFAULT '',
    p_shared_post_id UUID DEFAULT NULL,
    p_message_type TEXT DEFAULT 'text',
    p_media_url TEXT DEFAULT NULL,
    p_audio_duration_ms BIGINT DEFAULT 0,
    p_reply_to_id UUID DEFAULT NULL
)
RETURNS TABLE(
    id UUID,
    sender_id UUID,
    sender_username TEXT,
    recipient_id UUID,
    body TEXT,
    shared_post_id UUID,
    message_type TEXT,
    media_url TEXT,
    audio_duration_ms BIGINT,
    reply_to_id UUID,
    reply_preview TEXT,
    reply_sender_username TEXT,
    reaction TEXT,
    is_read BOOLEAN,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean_body TEXT := left(trim(coalesce(p_body, '')), 1000);
    v_clean_media TEXT := NULLIF(trim(coalesce(p_media_url, '')), '');
    v_type TEXT := CASE
        WHEN lower(coalesce(p_message_type, '')) IN ('text', 'image', 'audio', 'post') THEN lower(p_message_type)
        WHEN p_shared_post_id IS NOT NULL THEN 'post'
        ELSE 'text'
    END;
    v_msg public.direct_messages;
    v_reply_preview TEXT := NULL;
    v_reply_sender TEXT := NULL;
BEGIN
    IF v_user.id = p_recipient_id THEN
        RAISE EXCEPTION 'INVALID_DM: You cannot message yourself.';
    END IF;
    IF v_clean_body = '' AND p_shared_post_id IS NULL AND v_clean_media IS NULL THEN
        RAISE EXCEPTION 'EMPTY_DM: Enter a message.';
    END IF;
    IF EXISTS (
        SELECT 1 FROM public.blocks
        WHERE (blocker_id = v_user.id AND blocked_id = p_recipient_id)
           OR (blocker_id = p_recipient_id AND blocked_id = v_user.id)
    ) THEN
        RAISE EXCEPTION 'BLOCKED: Cannot send messages to this user.';
    END IF;

    INSERT INTO public.direct_messages (
        sender_id, recipient_id, body, shared_post_id, message_type, media_url, audio_duration_ms, reply_to_id
    )
    VALUES (
        v_user.id, p_recipient_id, v_clean_body, p_shared_post_id, v_type, v_clean_media,
        GREATEST(0, coalesce(p_audio_duration_ms, 0)), p_reply_to_id
    )
    RETURNING * INTO v_msg;

    IF p_reply_to_id IS NOT NULL THEN
        SELECT
            CASE
                WHEN rm.is_deleted THEN 'Unsent message'
                WHEN rm.message_type = 'audio' THEN 'Voice message'
                WHEN rm.message_type = 'image' THEN 'Photo'
                WHEN rm.body <> '' THEN left(rm.body, 80)
                ELSE 'Shared a post'
            END,
            ru.username
        INTO v_reply_preview, v_reply_sender
        FROM public.direct_messages rm
        JOIN public.users ru ON ru.id = rm.sender_id
        WHERE rm.id = p_reply_to_id;
    END IF;

    RETURN QUERY
    SELECT
        v_msg.id,
        v_msg.sender_id,
        v_user.username AS sender_username,
        v_msg.recipient_id,
        v_msg.body,
        v_msg.shared_post_id,
        v_msg.message_type,
        v_msg.media_url,
        v_msg.audio_duration_ms,
        v_msg.reply_to_id,
        v_reply_preview AS reply_preview,
        v_reply_sender AS reply_sender_username,
        v_msg.reaction,
        v_msg.is_read,
        v_msg.created_at;
END;
$$;

DROP FUNCTION IF EXISTS public.get_dm_conversations(TEXT);
CREATE OR REPLACE FUNCTION public.get_dm_conversations(p_session_token TEXT)
RETURNS TABLE(
    partner_id UUID,
    partner_username TEXT,
    partner_avatar_url TEXT,
    last_message TEXT,
    last_message_at TIMESTAMPTZ,
    unread_count BIGINT
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    WITH scoped AS (
        SELECT
            CASE WHEN dm.sender_id = v_user.id THEN dm.recipient_id ELSE dm.sender_id END AS other_id,
            dm.body,
            dm.message_type,
            dm.shared_post_id,
            dm.created_at,
            (dm.recipient_id = v_user.id AND NOT dm.is_read) AS is_unread
        FROM public.direct_messages dm
        WHERE NOT coalesce(dm.is_deleted, FALSE)
          AND (dm.sender_id = v_user.id OR dm.recipient_id = v_user.id)
    ),
    latest AS (
        SELECT DISTINCT ON (other_id)
            other_id,
            CASE
                WHEN message_type = 'audio' THEN 'Voice message'
                WHEN message_type = 'image' THEN CASE WHEN body <> '' THEN 'Photo: ' || body ELSE 'Sent a photo' END
                WHEN body <> '' THEN body
                ELSE 'Shared a post'
            END AS preview,
            created_at
        FROM scoped
        ORDER BY other_id, created_at DESC
    ),
    unreads AS (
        SELECT other_id, count(*) FILTER (WHERE is_unread) AS cnt
        FROM scoped
        GROUP BY other_id
    )
    SELECT
        u.id AS partner_id,
        u.username AS partner_username,
        u.avatar_url AS partner_avatar_url,
        l.preview AS last_message,
        l.created_at AS last_message_at,
        coalesce(ur.cnt, 0) AS unread_count
    FROM latest l
    JOIN public.users u ON u.id = l.other_id
    LEFT JOIN unreads ur ON ur.other_id = l.other_id
    WHERE NOT EXISTS (
        SELECT 1 FROM public.blocks b WHERE b.blocker_id = v_user.id AND b.blocked_id = u.id
    )
    ORDER BY l.created_at DESC;
END;
$$;

DROP FUNCTION IF EXISTS public.get_dm_messages(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.get_dm_messages(p_session_token TEXT, p_partner_id UUID)
RETURNS TABLE(
    id UUID,
    sender_id UUID,
    sender_username TEXT,
    recipient_id UUID,
    body TEXT,
    shared_post_id UUID,
    message_type TEXT,
    media_url TEXT,
    audio_duration_ms BIGINT,
    reply_to_id UUID,
    reply_preview TEXT,
    reply_sender_username TEXT,
    reaction TEXT,
    is_read BOOLEAN,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    UPDATE public.direct_messages dm
    SET is_read = TRUE
    WHERE dm.sender_id = p_partner_id AND dm.recipient_id = v_user.id AND NOT dm.is_read;

    RETURN QUERY
    SELECT
        dm.id,
        dm.sender_id,
        u.username AS sender_username,
        dm.recipient_id,
        dm.body,
        dm.shared_post_id,
        coalesce(dm.message_type, 'text') AS message_type,
        dm.media_url,
        coalesce(dm.audio_duration_ms, 0) AS audio_duration_ms,
        dm.reply_to_id,
        CASE
            WHEN rm.id IS NULL THEN NULL
            WHEN rm.is_deleted THEN 'Unsent message'
            WHEN rm.message_type = 'audio' THEN 'Voice message'
            WHEN rm.message_type = 'image' THEN 'Photo'
            WHEN rm.body <> '' THEN left(rm.body, 80)
            ELSE 'Shared a post'
        END AS reply_preview,
        ru.username AS reply_sender_username,
        dm.reaction,
        dm.is_read,
        dm.created_at
    FROM public.direct_messages dm
    JOIN public.users u ON u.id = dm.sender_id
    LEFT JOIN public.direct_messages rm ON rm.id = dm.reply_to_id
    LEFT JOIN public.users ru ON ru.id = rm.sender_id
    WHERE NOT coalesce(dm.is_deleted, FALSE)
      AND (
          (dm.sender_id = v_user.id AND dm.recipient_id = p_partner_id)
          OR (dm.sender_id = p_partner_id AND dm.recipient_id = v_user.id)
      )
    ORDER BY dm.created_at ASC
    LIMIT 150;
END;
$$;

DROP FUNCTION IF EXISTS public.react_to_dm(TEXT, UUID, TEXT);
CREATE OR REPLACE FUNCTION public.react_to_dm(
    p_session_token TEXT,
    p_message_id UUID,
    p_reaction TEXT DEFAULT NULL
)
RETURNS TEXT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean TEXT := NULLIF(left(trim(coalesce(p_reaction, '')), 16), '');
    v_current TEXT;
    v_next TEXT;
BEGIN
    SELECT dm.reaction INTO v_current
    FROM public.direct_messages dm
    WHERE dm.id = p_message_id
      AND (dm.sender_id = v_user.id OR dm.recipient_id = v_user.id)
      AND NOT coalesce(dm.is_deleted, FALSE);

    IF NOT FOUND THEN
        RAISE EXCEPTION 'NOT_FOUND: Message not accessible.';
    END IF;

    v_next := CASE WHEN v_current = v_clean THEN NULL ELSE v_clean END;
    UPDATE public.direct_messages SET reaction = v_next WHERE id = p_message_id;
    RETURN coalesce(v_next, '');
END;
$$;

DROP FUNCTION IF EXISTS public.unsend_dm(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.unsend_dm(p_session_token TEXT, p_message_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_updated INT;
BEGIN
    UPDATE public.direct_messages
    SET is_deleted = TRUE, body = '', media_url = NULL, reaction = NULL
    WHERE id = p_message_id AND sender_id = v_user.id;
    GET DIAGNOSTICS v_updated = ROW_COUNT;
    RETURN v_updated > 0;
END;
$$;

DROP FUNCTION IF EXISTS public.upsert_user_note(TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.upsert_user_note(p_session_token TEXT, p_body TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean TEXT := left(trim(coalesce(p_body, '')), 60);
BEGIN
    IF v_clean = '' THEN
        DELETE FROM public.user_notes WHERE user_id = v_user.id;
        RETURN TRUE;
    END IF;

    INSERT INTO public.user_notes (user_id, body, created_at, expires_at)
    VALUES (v_user.id, v_clean, now(), now() + interval '24 hours')
    ON CONFLICT (user_id) DO UPDATE SET
        body = EXCLUDED.body,
        created_at = now(),
        expires_at = now() + interval '24 hours';

    RETURN TRUE;
END;
$$;

DROP FUNCTION IF EXISTS public.get_active_notes(TEXT);
CREATE OR REPLACE FUNCTION public.get_active_notes(p_session_token TEXT)
RETURNS TABLE(
    user_id UUID,
    username TEXT,
    avatar_url TEXT,
    body TEXT,
    created_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT
        n.user_id,
        u.username,
        u.avatar_url,
        n.body,
        n.created_at,
        n.expires_at
    FROM public.user_notes n
    JOIN public.users u ON u.id = n.user_id
    WHERE n.expires_at > now()
      AND NOT EXISTS (
          SELECT 1 FROM public.blocks b WHERE b.blocker_id = v_user.id AND b.blocked_id = n.user_id
      )
      AND (
          n.user_id = v_user.id
          OR NOT coalesce(u.is_private, FALSE)
          OR EXISTS (
              SELECT 1 FROM public.follows f
              WHERE f.follower_id = v_user.id AND f.following_id = n.user_id
          )
      )
    ORDER BY (n.user_id = v_user.id) DESC, n.created_at DESC
    LIMIT 30;
END;
$$;

-- 11. Activity / Notifications
DROP FUNCTION IF EXISTS public.get_my_notifications(TEXT);
CREATE OR REPLACE FUNCTION public.get_my_notifications(p_session_token TEXT)
RETURNS TABLE(
    id UUID,
    recipient_id UUID,
    actor_id UUID,
    actor_username TEXT,
    actor_avatar_url TEXT,
    type TEXT,
    post_id UUID,
    post_preview_url TEXT,
    message TEXT,
    is_read BOOLEAN,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT
        n.id,
        n.recipient_id,
        n.actor_id,
        coalesce(u.username, n.actor_username),
        u.avatar_url,
        n.type,
        n.post_id,
        coalesce(p.thumbnail_url, p.media_url),
        n.message,
        n.is_read,
        n.created_at
    FROM public.notifications n
    LEFT JOIN public.users u ON u.id = n.actor_id
    LEFT JOIN public.posts p ON p.id = n.post_id
    WHERE n.recipient_id = v_user.id
      AND n.actor_id <> v_user.id
      AND NOT EXISTS (
          SELECT 1 FROM public.blocks b WHERE b.blocker_id = v_user.id AND b.blocked_id = n.actor_id
      )
    ORDER BY n.created_at DESC
    LIMIT 80;
END;
$$;

CREATE OR REPLACE FUNCTION public.mark_notifications_read(p_session_token TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    UPDATE public.notifications SET is_read = TRUE
    WHERE recipient_id = v_user.id AND NOT is_read;
    RETURN TRUE;
END;
$$;

-- 12. Follow, Private Accounts, Follow Requests, Close Friends & Archive
DROP FUNCTION IF EXISTS public.toggle_follow_user(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.toggle_follow_user(p_session_token TEXT, p_target_user_id UUID)
RETURNS TABLE(is_following BOOLEAN, is_requested BOOLEAN, follower_count BIGINT)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_target_private BOOLEAN := FALSE;
    v_following BOOLEAN := FALSE;
    v_requested BOOLEAN := FALSE;
    v_count BIGINT;
BEGIN
    IF v_user.id = p_target_user_id THEN
        RAISE EXCEPTION 'INVALID_FOLLOW: Cannot follow yourself.';
    END IF;

    SELECT coalesce(u.is_private, FALSE) INTO v_target_private
    FROM public.users u WHERE u.id = p_target_user_id;

    IF EXISTS (SELECT 1 FROM public.follows WHERE follower_id = v_user.id AND following_id = p_target_user_id) THEN
        DELETE FROM public.follows WHERE follower_id = v_user.id AND following_id = p_target_user_id;
        v_following := FALSE;
        v_requested := FALSE;
    ELSIF EXISTS (SELECT 1 FROM public.follow_requests WHERE requester_id = v_user.id AND target_id = p_target_user_id) THEN
        DELETE FROM public.follow_requests WHERE requester_id = v_user.id AND target_id = p_target_user_id;
        v_following := FALSE;
        v_requested := FALSE;
    ELSIF v_target_private THEN
        INSERT INTO public.follow_requests (requester_id, target_id)
        VALUES (v_user.id, p_target_user_id)
        ON CONFLICT DO NOTHING;
        v_following := FALSE;
        v_requested := TRUE;
        INSERT INTO public.notifications (recipient_id, actor_id, actor_username, type, message)
        VALUES (p_target_user_id, v_user.id, v_user.username, 'follow_request', 'requested to follow you');
    ELSE
        INSERT INTO public.follows (follower_id, following_id) VALUES (v_user.id, p_target_user_id) ON CONFLICT DO NOTHING;
        v_following := TRUE;
        v_requested := FALSE;
        INSERT INTO public.notifications (recipient_id, actor_id, actor_username, type, message)
        VALUES (p_target_user_id, v_user.id, v_user.username, 'follow', 'started following you');
    END IF;

    SELECT count(*) INTO v_count FROM public.follows WHERE following_id = p_target_user_id;
    RETURN QUERY SELECT v_following, v_requested, v_count;
END;
$$;

DROP FUNCTION IF EXISTS public.set_account_privacy(TEXT, BOOLEAN);
CREATE OR REPLACE FUNCTION public.set_account_privacy(p_session_token TEXT, p_is_private BOOLEAN)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_next BOOLEAN := coalesce(p_is_private, FALSE);
BEGIN
    UPDATE public.users SET is_private = v_next WHERE id = v_user.id;

    -- Switching from Private to Public automatically approves all pending follow requests
    IF NOT v_next THEN
        INSERT INTO public.follows (follower_id, following_id)
        SELECT fr.requester_id, v_user.id
        FROM public.follow_requests fr
        WHERE fr.target_id = v_user.id
        ON CONFLICT DO NOTHING;

        DELETE FROM public.follow_requests WHERE target_id = v_user.id;
    END IF;

    RETURN v_next;
END;
$$;

DROP FUNCTION IF EXISTS public.get_pending_follow_requests(TEXT);
CREATE OR REPLACE FUNCTION public.get_pending_follow_requests(p_session_token TEXT)
RETURNS TABLE(id UUID, username TEXT, bio TEXT, avatar_url TEXT, created_at TIMESTAMPTZ)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT u.id, u.username, u.bio, u.avatar_url, fr.created_at
    FROM public.follow_requests fr
    JOIN public.users u ON u.id = fr.requester_id
    WHERE fr.target_id = v_user.id
      AND NOT EXISTS (
          SELECT 1 FROM public.blocks b WHERE b.blocker_id = v_user.id AND b.blocked_id = u.id
      )
    ORDER BY fr.created_at DESC;
END;
$$;

DROP FUNCTION IF EXISTS public.get_my_sent_follow_request_ids(TEXT);
CREATE OR REPLACE FUNCTION public.get_my_sent_follow_request_ids(p_session_token TEXT)
RETURNS TABLE(target_id UUID)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT fr.target_id
    FROM public.follow_requests fr
    WHERE fr.requester_id = v_user.id;
END;
$$;

DROP FUNCTION IF EXISTS public.respond_follow_request(TEXT, UUID, BOOLEAN);
CREATE OR REPLACE FUNCTION public.respond_follow_request(
    p_session_token TEXT,
    p_requester_id UUID,
    p_approve BOOLEAN
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_deleted INT;
BEGIN
    DELETE FROM public.follow_requests
    WHERE requester_id = p_requester_id AND target_id = v_user.id;
    GET DIAGNOSTICS v_deleted = ROW_COUNT;

    IF v_deleted > 0 AND coalesce(p_approve, FALSE) THEN
        INSERT INTO public.follows (follower_id, following_id)
        VALUES (p_requester_id, v_user.id)
        ON CONFLICT DO NOTHING;

        INSERT INTO public.notifications (recipient_id, actor_id, actor_username, type, message)
        VALUES (p_requester_id, v_user.id, v_user.username, 'follow', 'accepted your follow request');
    END IF;

    RETURN v_deleted > 0;
END;
$$;

DROP FUNCTION IF EXISTS public.toggle_close_friend(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.toggle_close_friend(p_session_token TEXT, p_friend_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF v_user.id = p_friend_id THEN
        RETURN FALSE;
    END IF;

    IF EXISTS (SELECT 1 FROM public.close_friends WHERE owner_id = v_user.id AND friend_id = p_friend_id) THEN
        DELETE FROM public.close_friends WHERE owner_id = v_user.id AND friend_id = p_friend_id;
        RETURN FALSE;
    ELSE
        INSERT INTO public.close_friends (owner_id, friend_id)
        VALUES (v_user.id, p_friend_id)
        ON CONFLICT DO NOTHING;
        RETURN TRUE;
    END IF;
END;
$$;

DROP FUNCTION IF EXISTS public.get_my_close_friends(TEXT);
CREATE OR REPLACE FUNCTION public.get_my_close_friends(p_session_token TEXT)
RETURNS TABLE(id UUID, username TEXT, bio TEXT, avatar_url TEXT, created_at TIMESTAMPTZ)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT u.id, u.username, u.bio, u.avatar_url, cf.created_at
    FROM public.close_friends cf
    JOIN public.users u ON u.id = cf.friend_id
    WHERE cf.owner_id = v_user.id
    ORDER BY cf.created_at DESC;
END;
$$;

DROP FUNCTION IF EXISTS public.set_post_archived(TEXT, UUID, BOOLEAN);
CREATE OR REPLACE FUNCTION public.set_post_archived(
    p_session_token TEXT,
    p_post_id UUID,
    p_archived BOOLEAN
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_updated INT;
BEGIN
    UPDATE public.posts
    SET is_archived = coalesce(p_archived, FALSE)
    WHERE id = p_post_id AND user_id = v_user.id;
    GET DIAGNOSTICS v_updated = ROW_COUNT;
    RETURN v_updated > 0;
END;
$$;

DROP FUNCTION IF EXISTS public.get_my_archived_posts(TEXT);
CREATE OR REPLACE FUNCTION public.get_my_archived_posts(p_session_token TEXT)
RETURNS SETOF public.posts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT p.*
    FROM public.posts p
    WHERE p.user_id = v_user.id AND coalesce(p.is_archived, FALSE) = TRUE
    ORDER BY p.created_at DESC;
END;
$$;

DROP FUNCTION IF EXISTS public.get_visible_feed_posts(TEXT, INT);
CREATE OR REPLACE FUNCTION public.get_visible_feed_posts(
    p_session_token TEXT,
    p_limit INT DEFAULT 80
)
RETURNS SETOF public.posts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT p.*
    FROM public.posts p
    JOIN public.users u ON u.id = p.user_id
    WHERE NOT coalesce(p.is_archived, FALSE)
      AND (
          coalesce(v_user.is_developer, FALSE)
          OR (
              NOT coalesce(u.is_developer, FALSE)
              AND NOT coalesce(u.is_suspended, FALSE)
              AND (p.user_id = v_user.id OR NOT coalesce(p.is_private, FALSE))
              AND NOT EXISTS (
                  SELECT 1 FROM public.blocks b
                  WHERE b.blocker_id = v_user.id AND b.blocked_id = p.user_id
              )
              AND (
                  p.user_id = v_user.id
                  OR NOT coalesce(u.is_private, FALSE)
                  OR EXISTS (
                      SELECT 1 FROM public.follows f
                      WHERE f.follower_id = v_user.id AND f.following_id = p.user_id
                  )
              )
          )
      )
    ORDER BY p.created_at DESC
    LIMIT LEAST(GREATEST(coalesce(p_limit, 80), 1), 200);
END;
$$;

-- Discover Algorithm: highest-engagement public posts (likes & comments) from non-followed accounts
DROP FUNCTION IF EXISTS public.get_discover_posts(TEXT, INT);
CREATE OR REPLACE FUNCTION public.get_discover_posts(
    p_session_token TEXT,
    p_limit INT DEFAULT 60
)
RETURNS SETOF public.posts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT p.*
    FROM public.posts p
    JOIN public.users u ON u.id = p.user_id
    LEFT JOIN (
        SELECT l.post_id, COUNT(*)::BIGINT AS like_count
        FROM public.likes l
        GROUP BY l.post_id
    ) lk ON lk.post_id = p.id
    LEFT JOIN (
        SELECT c.post_id, COUNT(*)::BIGINT AS comment_count
        FROM public.comments c
        GROUP BY c.post_id
    ) cm ON cm.post_id = p.id
    WHERE p.user_id <> v_user.id
      AND NOT coalesce(u.is_developer, FALSE)
      AND NOT coalesce(u.is_suspended, FALSE)
      AND NOT coalesce(p.is_archived, FALSE)
      AND (
          coalesce(v_user.is_developer, FALSE)
          OR (
              NOT coalesce(p.is_private, FALSE)
              AND NOT coalesce(u.is_private, FALSE)
              AND NOT EXISTS (
                  SELECT 1 FROM public.follows f
                  WHERE f.follower_id = v_user.id AND f.following_id = p.user_id
              )
              AND NOT EXISTS (
                  SELECT 1 FROM public.blocks b
                  WHERE (b.blocker_id = v_user.id AND b.blocked_id = p.user_id)
                     OR (b.blocker_id = p.user_id AND b.blocked_id = v_user.id)
              )
          )
      )
    ORDER BY
        (coalesce(lk.like_count, 0) * 2 + coalesce(cm.comment_count, 0) * 3) DESC,
        (coalesce(lk.like_count, 0) + coalesce(cm.comment_count, 0)) DESC,
        p.created_at DESC
    LIMIT LEAST(GREATEST(coalesce(p_limit, 60), 1), 120);
END;
$$;

-- Explore Trending Algorithm: surfaces the highest-scoring public posts to ALL users
-- Formula: ((likes * 1.5 + comments * 3.0 + 1.0) / POWER(ageHours + 2.0, 1.35)) * 100.0
DROP FUNCTION IF EXISTS public.get_explore_trending_posts(TEXT, INT);
CREATE OR REPLACE FUNCTION public.get_explore_trending_posts(
    p_session_token TEXT,
    p_limit INT DEFAULT 60
)
RETURNS SETOF public.posts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT p.*
    FROM public.posts p
    JOIN public.users u ON u.id = p.user_id
    LEFT JOIN (
        SELECT l.post_id, COUNT(*)::BIGINT AS like_count
        FROM public.likes l
        GROUP BY l.post_id
    ) lk ON lk.post_id = p.id
    LEFT JOIN (
        SELECT c.post_id, COUNT(*)::BIGINT AS comment_count
        FROM public.comments c
        GROUP BY c.post_id
    ) cm ON cm.post_id = p.id
    WHERE NOT coalesce(u.is_developer, FALSE)
      AND NOT coalesce(u.is_suspended, FALSE)
      AND NOT coalesce(p.is_archived, FALSE)
      AND (
          coalesce(v_user.is_developer, FALSE)
          OR (
              NOT coalesce(p.is_private, FALSE)
              AND NOT coalesce(u.is_private, FALSE)
              AND NOT EXISTS (
                  SELECT 1 FROM public.blocks b
                  WHERE (b.blocker_id = v_user.id AND b.blocked_id = p.user_id)
                     OR (b.blocker_id = p.user_id AND b.blocked_id = v_user.id)
              )
          )
      )
    ORDER BY
        (
            (coalesce(lk.like_count, 0)::DOUBLE PRECISION * 1.5
             + coalesce(cm.comment_count, 0)::DOUBLE PRECISION * 3.0
             + 1.0)
            / POWER(
                GREATEST(0.0, EXTRACT(EPOCH FROM (now() - p.created_at)) / 3600.0) + 2.0,
                1.35
            )
        ) * 100.0 DESC,
        (coalesce(lk.like_count, 0) + coalesce(cm.comment_count, 0) * 2) DESC,
        p.created_at DESC
    LIMIT LEAST(GREATEST(coalesce(p_limit, 60), 1), 120);
END;
$$;

DROP FUNCTION IF EXISTS public.get_visible_user_posts(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.get_visible_user_posts(
    p_session_token TEXT,
    p_target_user_id UUID
)
RETURNS SETOF public.posts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_target_private BOOLEAN := FALSE;
    v_target_developer BOOLEAN := FALSE;
BEGIN
    SELECT coalesce(u.is_private, FALSE), coalesce(u.is_developer, FALSE)
    INTO v_target_private, v_target_developer
    FROM public.users u WHERE u.id = p_target_user_id;

    -- Regular users can never inspect a hidden developer account
    IF v_target_developer AND NOT coalesce(v_user.is_developer, FALSE) THEN
        RETURN;
    END IF;

    -- Developer account can inspect any private profile without following
    IF NOT coalesce(v_user.is_developer, FALSE)
       AND p_target_user_id <> v_user.id
       AND v_target_private
       AND NOT EXISTS (
           SELECT 1 FROM public.follows f
           WHERE f.follower_id = v_user.id AND f.following_id = p_target_user_id
       ) THEN
        RETURN;
    END IF;

    RETURN QUERY
    SELECT p.*
    FROM public.posts p
    WHERE p.user_id = p_target_user_id
      AND NOT coalesce(p.is_archived, FALSE)
      AND (
          coalesce(v_user.is_developer, FALSE)
          OR p.user_id = v_user.id
          OR NOT coalesce(p.is_private, FALSE)
      )
    ORDER BY p.created_at DESC;
END;
$$;

DROP FUNCTION IF EXISTS public.get_visible_post_by_id(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.get_visible_post_by_id(
    p_session_token TEXT,
    p_post_id UUID
)
RETURNS SETOF public.posts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT p.*
    FROM public.posts p
    JOIN public.users u ON u.id = p.user_id
    WHERE p.id = p_post_id
      AND (
          coalesce(v_user.is_developer, FALSE)
          OR p.user_id = v_user.id
          OR (
              NOT coalesce(u.is_developer, FALSE)
              AND NOT coalesce(u.is_suspended, FALSE)
              AND NOT coalesce(p.is_archived, FALSE)
              AND NOT coalesce(p.is_private, FALSE)
              AND NOT EXISTS (
                  SELECT 1 FROM public.blocks b
                  WHERE (b.blocker_id = v_user.id AND b.blocked_id = p.user_id)
                     OR (b.blocker_id = p.user_id AND b.blocked_id = v_user.id)
              )
              AND (
                  NOT coalesce(u.is_private, FALSE)
                  OR EXISTS (
                      SELECT 1 FROM public.follows f
                      WHERE f.follower_id = v_user.id AND f.following_id = p.user_id
                  )
              )
          )
      )
    LIMIT 1;
END;
$$;

-- 13. Blocks, Reports & Search
CREATE OR REPLACE FUNCTION public.block_target_user(p_session_token TEXT, p_blocked_user_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF v_user.id = p_blocked_user_id THEN
        RETURN FALSE;
    END IF;

    INSERT INTO public.blocks (blocker_id, blocked_id)
    VALUES (v_user.id, p_blocked_user_id)
    ON CONFLICT DO NOTHING;

    DELETE FROM public.follows
    WHERE (follower_id = v_user.id AND following_id = p_blocked_user_id)
       OR (follower_id = p_blocked_user_id AND following_id = v_user.id);

    RETURN TRUE;
END;
$$;

CREATE OR REPLACE FUNCTION public.unblock_target_user(p_session_token TEXT, p_blocked_user_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    DELETE FROM public.blocks WHERE blocker_id = v_user.id AND blocked_id = p_blocked_user_id;
    RETURN TRUE;
END;
$$;

DROP FUNCTION IF EXISTS public.get_my_blocked_users(TEXT);
CREATE OR REPLACE FUNCTION public.get_my_blocked_users(p_session_token TEXT)
RETURNS TABLE(id UUID, username TEXT, bio TEXT, avatar_url TEXT, created_at TIMESTAMPTZ)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT u.id, u.username, u.bio, u.avatar_url, b.created_at
    FROM public.blocks b
    JOIN public.users u ON u.id = b.blocked_id
    WHERE b.blocker_id = v_user.id
    ORDER BY b.created_at DESC;
END;
$$;

CREATE OR REPLACE FUNCTION public.report_content(
    p_session_token TEXT,
    p_target_post_id UUID DEFAULT NULL,
    p_target_user_id UUID DEFAULT NULL,
    p_reason TEXT DEFAULT 'Inappropriate content'
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean_reason TEXT := left(trim(coalesce(p_reason, 'Inappropriate content')), 300);
BEGIN
    INSERT INTO public.reports (reporter_id, target_post_id, target_user_id, reason)
    VALUES (v_user.id, p_target_post_id, p_target_user_id, v_clean_reason);
    RETURN TRUE;
END;
$$;

DROP FUNCTION IF EXISTS public.search_profiles(TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.search_profiles(p_query TEXT, p_session_token TEXT DEFAULT NULL)
RETURNS TABLE(id UUID, username TEXT, bio TEXT, avatar_url TEXT, created_at TIMESTAMPTZ)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_caller_id UUID := NULL;
    v_clean_query TEXT := lower(trim(coalesce(p_query, '')));
BEGIN
    IF p_session_token IS NOT NULL AND length(p_session_token) >= 32 THEN
        SELECT s.user_id INTO v_caller_id
        FROM public.user_sessions s
        WHERE s.token_hash = encode(digest(p_session_token, 'sha256'), 'hex');
    END IF;

    RETURN QUERY
    SELECT u.id, u.username, u.bio, u.avatar_url, u.created_at
    FROM public.users u
    WHERE NOT coalesce(u.is_developer, FALSE)
      AND (v_clean_query = '' OR lower(u.username) LIKE '%' || replace(replace(v_clean_query, '%', '\%'), '_', '\_') || '%' ESCAPE '\')
      AND (v_caller_id IS NULL OR NOT EXISTS (
          SELECT 1 FROM public.blocks b WHERE b.blocker_id = v_caller_id AND b.blocked_id = u.id
      ))
    ORDER BY
      CASE WHEN lower(u.username) = v_clean_query THEN 0
           WHEN lower(u.username) LIKE v_clean_query || '%' THEN 1
           ELSE 2 END,
      u.created_at DESC
    LIMIT 40;
END;
$$;

-- 13b. Central Managed Storage Pool (Developer-configured profiles; zero setup for users)
-- Add as many profiles as you want (Cloudinary unsigned presets, additional Supabase Storage projects,
-- or Catbox userhashes). Never store private API secrets here — only public unsigned presets / public keys.
CREATE TABLE IF NOT EXISTS public.storage_profiles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    label TEXT NOT NULL,
    provider TEXT NOT NULL CHECK (provider IN ('cloudinary', 'supabase_storage', 'catbox', 'freeimage', 'quax')),
    endpoint_url TEXT NOT NULL DEFAULT '',
    upload_preset TEXT NOT NULL DEFAULT '',
    public_key TEXT NOT NULL DEFAULT '',
    media_scope TEXT NOT NULL DEFAULT 'all' CHECK (media_scope IN ('all', 'image', 'video', 'story')),
    priority INT NOT NULL DEFAULT 100,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    is_full BOOLEAN NOT NULL DEFAULT FALSE,
    bytes_uploaded BIGINT NOT NULL DEFAULT 0,
    quota_limit_bytes BIGINT,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS storage_profiles_active_idx
    ON public.storage_profiles (is_active, is_full, priority, bytes_uploaded);

ALTER TABLE public.storage_profiles ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.storage_profiles FROM anon, authenticated;

DROP FUNCTION IF EXISTS public.get_active_storage_profiles(TEXT);
CREATE OR REPLACE FUNCTION public.get_active_storage_profiles(p_media_scope TEXT DEFAULT 'all')
RETURNS TABLE(
    id UUID,
    label TEXT,
    provider TEXT,
    endpoint_url TEXT,
    upload_preset TEXT,
    public_key TEXT,
    media_scope TEXT,
    priority INT,
    bytes_uploaded BIGINT,
    quota_limit_bytes BIGINT
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_scope TEXT := lower(trim(coalesce(p_media_scope, 'all')));
BEGIN
    RETURN QUERY
    SELECT
        sp.id,
        sp.label,
        sp.provider,
        sp.endpoint_url,
        sp.upload_preset,
        sp.public_key,
        sp.media_scope,
        sp.priority,
        sp.bytes_uploaded,
        sp.quota_limit_bytes
    FROM public.storage_profiles sp
    WHERE sp.is_active = TRUE
      AND sp.is_full = FALSE
      AND (sp.quota_limit_bytes IS NULL OR sp.bytes_uploaded < sp.quota_limit_bytes)
      AND (sp.media_scope = 'all' OR sp.media_scope = v_scope)
    ORDER BY sp.priority ASC, sp.bytes_uploaded ASC, sp.created_at ASC
    LIMIT 12;
END;
$$;

DROP FUNCTION IF EXISTS public.report_storage_profile_usage(TEXT, UUID, BIGINT);
CREATE OR REPLACE FUNCTION public.report_storage_profile_usage(
    p_session_token TEXT,
    p_profile_id UUID,
    p_bytes BIGINT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_safe_bytes BIGINT := greatest(coalesce(p_bytes, 0), 0);
BEGIN
    IF v_user.id IS NULL THEN
        RETURN FALSE;
    END IF;

    UPDATE public.storage_profiles
    SET
        bytes_uploaded = bytes_uploaded + v_safe_bytes,
        is_full = CASE
            WHEN quota_limit_bytes IS NOT NULL AND (bytes_uploaded + v_safe_bytes) >= quota_limit_bytes THEN TRUE
            ELSE is_full
        END,
        last_error = NULL
    WHERE id = p_profile_id;

    RETURN TRUE;
END;
$$;

DROP FUNCTION IF EXISTS public.mark_storage_profile_full(TEXT, UUID, TEXT);
CREATE OR REPLACE FUNCTION public.mark_storage_profile_full(
    p_session_token TEXT,
    p_profile_id UUID,
    p_error TEXT DEFAULT ''
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF v_user.id IS NULL THEN
        RETURN FALSE;
    END IF;

    UPDATE public.storage_profiles
    SET
        is_full = TRUE,
        last_error = left(trim(coalesce(p_error, 'Storage quota reached')), 300)
    WHERE id = p_profile_id;

    RETURN TRUE;
END;
$$;

-- Example: How to add storage profiles to your pool at any time (no app rebuild needed):
--   -- Cloudinary Profile 1 (25 GB free, unsigned preset):
--   INSERT INTO public.storage_profiles (label, provider, endpoint_url, upload_preset, media_scope, priority, quota_limit_bytes)
--   VALUES ('Cloudinary Pool 1', 'cloudinary', 'YOUR_CLOUD_NAME_1', 'YOUR_UNSIGNED_PRESET_1', 'all', 10, 22000000000);
--
--   -- Cloudinary Profile 2 (automatically takes over when Pool 1 reaches quota):
--   INSERT INTO public.storage_profiles (label, provider, endpoint_url, upload_preset, media_scope, priority, quota_limit_bytes)
--   VALUES ('Cloudinary Pool 2', 'cloudinary', 'YOUR_CLOUD_NAME_2', 'YOUR_UNSIGNED_PRESET_2', 'all', 20, 22000000000);
--
--   -- Extra Supabase Storage Project (bucket 'media', switches before hitting 1 GB):
--   INSERT INTO public.storage_profiles (label, provider, endpoint_url, upload_preset, public_key, media_scope, priority, quota_limit_bytes)
--   VALUES ('Supabase Media 2', 'supabase_storage', 'https://YOUR_PROJECT_REF.supabase.co', 'media', 'YOUR_PUBLIC_ANON_KEY', 'video', 30, 900000000);

-- 13c. Stealth Developer Account Auth & Full Moderation RPCs
-- Zero hardcoded passwords: first-time activation claims @thecreator securely in the isolated
-- is_developer = TRUE namespace, binds the developer's device hash, and locks forever once claimed.
DROP FUNCTION IF EXISTS public.get_developer_claim_status();
CREATE OR REPLACE FUNCTION public.get_developer_claim_status()
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
BEGIN
    RETURN EXISTS (
        SELECT 1 FROM public.users
        WHERE coalesce(is_developer, FALSE) = TRUE
    );
END;
$$;

DROP FUNCTION IF EXISTS public.claim_developer_account(TEXT, TEXT, TEXT, TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.claim_developer_account(
    p_pin_digest TEXT,
    p_device_id TEXT,
    p_device_name TEXT DEFAULT 'Android Device',
    p_device_os TEXT DEFAULT 'Android',
    p_location_label TEXT DEFAULT 'Unknown location'
)
RETURNS TABLE(
    id UUID,
    username TEXT,
    bio TEXT,
    avatar_url TEXT,
    session_token TEXT,
    created_at TIMESTAMPTZ,
    is_developer BOOLEAN
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_clean_device TEXT := left(coalesce(NULLIF(trim(p_device_name), ''), 'Android Device'), 80);
    v_clean_os TEXT := left(coalesce(NULLIF(trim(p_device_os), ''), 'Android'), 40);
    v_clean_location TEXT := left(coalesce(NULLIF(trim(p_location_label), ''), 'Unknown location'), 100);
    v_device_hash TEXT;
    v_user public.users;
    v_raw_token TEXT;
    v_token_hash TEXT;
BEGIN
    PERFORM pg_advisory_xact_lock(7941978);

    IF EXISTS (SELECT 1 FROM public.users WHERE coalesce(is_developer, FALSE) = TRUE) THEN
        RAISE EXCEPTION 'DEV_ALREADY_CLAIMED: Developer account is already activated.' USING ERRCODE = '23505';
    END IF;

    IF p_pin_digest IS NULL OR length(p_pin_digest) < 32 THEN
        RAISE EXCEPTION 'INVALID_PASSWORD: Provide a valid password to activate developer access.';
    END IF;

    IF p_device_id IS NULL OR length(trim(p_device_id)) < 12 THEN
        RAISE EXCEPTION 'INVALID_DEVICE: Face-verified device binding is required.';
    END IF;

    v_device_hash := encode(digest(trim(p_device_id), 'sha256'), 'hex');

    INSERT INTO public.users (username, pin_hash, bio, is_private, is_developer, is_suspended, dev_device_id)
    VALUES (
        'thecreator',
        crypt(p_pin_digest, gen_salt('bf', 10)),
        '',
        TRUE,
        TRUE,
        FALSE,
        v_device_hash
    )
    RETURNING * INTO v_user;

    v_raw_token := encode(gen_random_bytes(32), 'hex');
    v_token_hash := encode(digest(v_raw_token, 'sha256'), 'hex');

    INSERT INTO public.user_sessions (token_hash, user_id, device_name, device_os, location_label, last_active_at)
    VALUES (v_token_hash, v_user.id, v_clean_device, v_clean_os, v_clean_location, now());

    RETURN QUERY SELECT v_user.id, v_user.username, v_user.bio, v_user.avatar_url, v_raw_token, v_user.created_at, TRUE;
END;
$$;

DROP FUNCTION IF EXISTS public.login_developer_account(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.login_developer_account(
    p_username TEXT,
    p_pin_digest TEXT,
    p_device_id TEXT,
    p_device_name TEXT DEFAULT 'Android Device',
    p_device_os TEXT DEFAULT 'Android',
    p_location_label TEXT DEFAULT 'Unknown location'
)
RETURNS TABLE(
    id UUID,
    username TEXT,
    bio TEXT,
    avatar_url TEXT,
    session_token TEXT,
    created_at TIMESTAMPTZ,
    is_developer BOOLEAN
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_clean_username TEXT := lower(trim(coalesce(p_username, '')));
    v_clean_device TEXT := left(coalesce(NULLIF(trim(p_device_name), ''), 'Android Device'), 80);
    v_clean_os TEXT := left(coalesce(NULLIF(trim(p_device_os), ''), 'Android'), 40);
    v_clean_location TEXT := left(coalesce(NULLIF(trim(p_location_label), ''), 'Unknown location'), 100);
    v_device_hash TEXT := encode(digest(trim(coalesce(p_device_id, '')), 'sha256'), 'hex');
    v_user public.users;
    v_raw_token TEXT;
    v_token_hash TEXT;
BEGIN
    IF v_clean_username <> 'thecreator' THEN
        RAISE EXCEPTION 'INVALID_CREDENTIALS: Incorrect developer credentials.' USING ERRCODE = '28P01';
    END IF;

    SELECT * INTO v_user
    FROM public.users u
    WHERE coalesce(u.is_developer, FALSE) = TRUE
      AND lower(u.username) = 'thecreator'
    LIMIT 1;

    IF NOT FOUND OR v_user.pin_hash <> crypt(coalesce(p_pin_digest, ''), v_user.pin_hash) THEN
        RAISE EXCEPTION 'INVALID_CREDENTIALS: Incorrect developer credentials.' USING ERRCODE = '28P01';
    END IF;

    IF v_user.dev_device_id IS NOT NULL AND v_user.dev_device_id <> v_device_hash THEN
        RAISE EXCEPTION 'DEVICE_NOT_AUTHORIZED: Developer access is locked to the enrolled biometric device.' USING ERRCODE = '28000';
    END IF;

    IF v_user.dev_device_id IS NULL AND length(trim(coalesce(p_device_id, ''))) >= 12 THEN
        UPDATE public.users SET dev_device_id = v_device_hash WHERE id = v_user.id;
    END IF;

    v_raw_token := encode(gen_random_bytes(32), 'hex');
    v_token_hash := encode(digest(v_raw_token, 'sha256'), 'hex');

    INSERT INTO public.user_sessions (token_hash, user_id, device_name, device_os, location_label, last_active_at)
    VALUES (v_token_hash, v_user.id, v_clean_device, v_clean_os, v_clean_location, now());

    RETURN QUERY SELECT v_user.id, v_user.username, v_user.bio, v_user.avatar_url, v_raw_token, v_user.created_at, TRUE;
END;
$$;

DROP FUNCTION IF EXISTS public.dev_get_all_users(TEXT);
CREATE OR REPLACE FUNCTION public.dev_get_all_users(p_session_token TEXT)
RETURNS TABLE(
    id UUID,
    username TEXT,
    bio TEXT,
    avatar_url TEXT,
    is_private BOOLEAN,
    is_suspended BOOLEAN,
    post_count BIGINT,
    follower_count BIGINT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF NOT coalesce(v_user.is_developer, FALSE) THEN
        RAISE EXCEPTION 'FORBIDDEN: Developer access required.' USING ERRCODE = '42501';
    END IF;

    RETURN QUERY
    SELECT
        u.id,
        u.username,
        u.bio,
        u.avatar_url,
        coalesce(u.is_private, FALSE) AS is_private,
        coalesce(u.is_suspended, FALSE) AS is_suspended,
        (SELECT count(*) FROM public.posts p WHERE p.user_id = u.id AND NOT coalesce(p.is_archived, FALSE)) AS post_count,
        (SELECT count(*) FROM public.follows f WHERE f.following_id = u.id) AS follower_count,
        u.created_at
    FROM public.users u
    WHERE NOT coalesce(u.is_developer, FALSE)
    ORDER BY u.created_at DESC;
END;
$$;

DROP FUNCTION IF EXISTS public.dev_get_recent_comments(TEXT, INT);
CREATE OR REPLACE FUNCTION public.dev_get_recent_comments(
    p_session_token TEXT,
    p_limit INT DEFAULT 100
)
RETURNS TABLE(
    id UUID,
    post_id UUID,
    user_id UUID,
    username TEXT,
    body TEXT,
    post_caption TEXT,
    post_author_username TEXT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF NOT coalesce(v_user.is_developer, FALSE) THEN
        RAISE EXCEPTION 'FORBIDDEN: Developer access required.' USING ERRCODE = '42501';
    END IF;

    RETURN QUERY
    SELECT
        c.id,
        c.post_id,
        c.user_id,
        coalesce(cu.username, c.username) AS username,
        c.body,
        coalesce(p.caption, '') AS post_caption,
        coalesce(pu.username, p.username, '') AS post_author_username,
        c.created_at
    FROM public.comments c
    LEFT JOIN public.users cu ON cu.id = c.user_id
    LEFT JOIN public.posts p ON p.id = c.post_id
    LEFT JOIN public.users pu ON pu.id = p.user_id
    ORDER BY c.created_at DESC
    LIMIT LEAST(GREATEST(coalesce(p_limit, 100), 1), 200);
END;
$$;

DROP FUNCTION IF EXISTS public.dev_get_reports(TEXT);
CREATE OR REPLACE FUNCTION public.dev_get_reports(p_session_token TEXT)
RETURNS TABLE(
    id UUID,
    reporter_id UUID,
    reporter_username TEXT,
    target_post_id UUID,
    target_user_id UUID,
    target_username TEXT,
    reason TEXT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF NOT coalesce(v_user.is_developer, FALSE) THEN
        RAISE EXCEPTION 'FORBIDDEN: Developer access required.' USING ERRCODE = '42501';
    END IF;

    RETURN QUERY
    SELECT
        r.id,
        r.reporter_id,
        coalesce(rep.username, 'user') AS reporter_username,
        r.target_post_id,
        r.target_user_id,
        coalesce(tu.username, pu.username, '') AS target_username,
        r.reason,
        r.created_at
    FROM public.reports r
    LEFT JOIN public.users rep ON rep.id = r.reporter_id
    LEFT JOIN public.users tu ON tu.id = r.target_user_id
    LEFT JOIN public.posts p ON p.id = r.target_post_id
    LEFT JOIN public.users pu ON pu.id = p.user_id
    ORDER BY r.created_at DESC
    LIMIT 100;
END;
$$;

DROP FUNCTION IF EXISTS public.dev_set_user_suspended(TEXT, UUID, BOOLEAN);
CREATE OR REPLACE FUNCTION public.dev_set_user_suspended(
    p_session_token TEXT,
    p_target_user_id UUID,
    p_suspended BOOLEAN
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_target public.users;
BEGIN
    IF NOT coalesce(v_user.is_developer, FALSE) THEN
        RAISE EXCEPTION 'FORBIDDEN: Developer access required.' USING ERRCODE = '42501';
    END IF;

    SELECT * INTO v_target FROM public.users WHERE id = p_target_user_id;
    IF NOT FOUND OR coalesce(v_target.is_developer, FALSE) THEN
        RAISE EXCEPTION 'NOT_FOUND: Target account cannot be modified.';
    END IF;

    UPDATE public.users
    SET is_suspended = coalesce(p_suspended, FALSE)
    WHERE id = p_target_user_id;

    IF coalesce(p_suspended, FALSE) THEN
        DELETE FROM public.user_sessions WHERE user_id = p_target_user_id;
    END IF;

    RETURN TRUE;
END;
$$;

DROP FUNCTION IF EXISTS public.dev_delete_user_account(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.dev_delete_user_account(
    p_session_token TEXT,
    p_target_user_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_deleted INT;
BEGIN
    IF NOT coalesce(v_user.is_developer, FALSE) THEN
        RAISE EXCEPTION 'FORBIDDEN: Developer access required.' USING ERRCODE = '42501';
    END IF;

    DELETE FROM public.users
    WHERE id = p_target_user_id
      AND NOT coalesce(is_developer, FALSE);
    GET DIAGNOSTICS v_deleted = ROW_COUNT;
    RETURN v_deleted > 0;
END;
$$;

-- 15. Group Chats (Tables, RLS & Session-Gated Management + Messaging RPCs)
CREATE TABLE IF NOT EXISTS public.group_chats (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name TEXT NOT NULL CHECK (char_length(trim(name)) BETWEEN 1 AND 60),
    avatar_url TEXT,
    creator_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.group_members (
    group_id UUID NOT NULL REFERENCES public.group_chats(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    role TEXT NOT NULL DEFAULT 'member' CHECK (role IN ('admin', 'member')),
    joined_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_read_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (group_id, user_id)
);

CREATE INDEX IF NOT EXISTS group_members_user_idx ON public.group_members (user_id, group_id);

CREATE TABLE IF NOT EXISTS public.group_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    group_id UUID NOT NULL REFERENCES public.group_chats(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    body TEXT NOT NULL DEFAULT '' CHECK (char_length(body) <= 1000),
    message_type TEXT NOT NULL DEFAULT 'text' CHECK (message_type IN ('text', 'image', 'audio', 'system')),
    media_url TEXT,
    audio_duration_ms BIGINT NOT NULL DEFAULT 0,
    reply_to_id UUID REFERENCES public.group_messages(id) ON DELETE SET NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS group_messages_group_created_idx ON public.group_messages (group_id, created_at ASC);

ALTER TABLE public.group_chats ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.group_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.group_messages ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.group_chats, public.group_members, public.group_messages FROM anon, authenticated;

DROP FUNCTION IF EXISTS public.create_group_chat(TEXT, TEXT, UUID[]);
CREATE OR REPLACE FUNCTION public.create_group_chat(
    p_session_token TEXT,
    p_name TEXT,
    p_member_ids UUID[]
)
RETURNS TABLE(
    group_id UUID,
    name TEXT,
    avatar_url TEXT,
    member_count BIGINT,
    last_message TEXT,
    last_message_at TIMESTAMPTZ,
    unread_count BIGINT,
    is_admin BOOLEAN
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean_name TEXT := left(trim(coalesce(p_name, '')), 60);
    v_group_id UUID;
    v_member UUID;
    v_cnt BIGINT;
BEGIN
    IF char_length(v_clean_name) = 0 THEN
        RAISE EXCEPTION 'INVALID_GROUP_NAME: Enter a group name.';
    END IF;

    INSERT INTO public.group_chats (name, creator_id)
    VALUES (v_clean_name, v_user.id)
    RETURNING id INTO v_group_id;

    INSERT INTO public.group_members (group_id, user_id, role, last_read_at)
    VALUES (v_group_id, v_user.id, 'admin', now())
    ON CONFLICT DO NOTHING;

    IF p_member_ids IS NOT NULL THEN
        FOREACH v_member IN ARRAY p_member_ids LOOP
            IF v_member IS NOT NULL AND v_member <> v_user.id THEN
                IF EXISTS (
                    SELECT 1 FROM public.users u
                    WHERE u.id = v_member
                      AND NOT coalesce(u.is_developer, FALSE)
                      AND NOT coalesce(u.is_suspended, FALSE)
                ) THEN
                    INSERT INTO public.group_members (group_id, user_id, role, last_read_at)
                    VALUES (v_group_id, v_member, 'member', now())
                    ON CONFLICT DO NOTHING;
                END IF;
            END IF;
        END LOOP;
    END IF;

    INSERT INTO public.group_messages (group_id, sender_id, body, message_type)
    VALUES (v_group_id, v_user.id, '@' || v_user.username || ' created the group', 'system');

    SELECT count(*) INTO v_cnt FROM public.group_members gm WHERE gm.group_id = v_group_id;

    RETURN QUERY
    SELECT
        v_group_id,
        v_clean_name,
        NULL::TEXT,
        v_cnt,
        '@' || v_user.username || ' created the group',
        now(),
        0::BIGINT,
        TRUE;
END;
$$;

DROP FUNCTION IF EXISTS public.get_group_conversations(TEXT);
CREATE OR REPLACE FUNCTION public.get_group_conversations(p_session_token TEXT)
RETURNS TABLE(
    group_id UUID,
    name TEXT,
    avatar_url TEXT,
    member_count BIGINT,
    last_message TEXT,
    last_message_at TIMESTAMPTZ,
    unread_count BIGINT,
    is_admin BOOLEAN
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    RETURN QUERY
    SELECT
        g.id AS group_id,
        g.name,
        g.avatar_url,
        (SELECT count(*) FROM public.group_members gm2 WHERE gm2.group_id = g.id) AS member_count,
        coalesce((
            SELECT CASE
                WHEN gm_msg.message_type = 'audio' THEN u_s.username || ': Voice message'
                WHEN gm_msg.message_type = 'image' THEN u_s.username || ': Sent a photo'
                WHEN gm_msg.message_type = 'system' THEN gm_msg.body
                ELSE u_s.username || ': ' || gm_msg.body
            END
            FROM public.group_messages gm_msg
            JOIN public.users u_s ON u_s.id = gm_msg.sender_id
            WHERE gm_msg.group_id = g.id AND NOT coalesce(gm_msg.is_deleted, FALSE)
            ORDER BY gm_msg.created_at DESC
            LIMIT 1
        ), 'New group') AS last_message,
        coalesce((
            SELECT max(gm_msg2.created_at)
            FROM public.group_messages gm_msg2
            WHERE gm_msg2.group_id = g.id AND NOT coalesce(gm_msg2.is_deleted, FALSE)
        ), g.created_at) AS last_message_at,
        (
            SELECT count(*)
            FROM public.group_messages gm_u
            WHERE gm_u.group_id = g.id
              AND NOT coalesce(gm_u.is_deleted, FALSE)
              AND gm_u.sender_id <> v_user.id
              AND gm_u.created_at > gm.last_read_at
        ) AS unread_count,
        (gm.role = 'admin') AS is_admin
    FROM public.group_members gm
    JOIN public.group_chats g ON g.id = gm.group_id
    WHERE gm.user_id = v_user.id
    ORDER BY last_message_at DESC;
END;
$$;

DROP FUNCTION IF EXISTS public.get_group_messages(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.get_group_messages(
    p_session_token TEXT,
    p_group_id UUID
)
RETURNS TABLE(
    id UUID,
    group_id UUID,
    sender_id UUID,
    sender_username TEXT,
    sender_avatar_url TEXT,
    body TEXT,
    message_type TEXT,
    media_url TEXT,
    audio_duration_ms BIGINT,
    reply_to_id UUID,
    reply_preview TEXT,
    reply_sender_username TEXT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM public.group_members gm
        WHERE gm.group_id = p_group_id AND gm.user_id = v_user.id
    ) THEN
        RAISE EXCEPTION 'FORBIDDEN: You are not a member of this group.';
    END IF;

    UPDATE public.group_members AS gm
    SET last_read_at = now()
    WHERE gm.group_id = p_group_id AND gm.user_id = v_user.id;

    RETURN QUERY
    SELECT
        m.id,
        m.group_id,
        m.sender_id,
        u.username AS sender_username,
        u.avatar_url AS sender_avatar_url,
        m.body,
        m.message_type,
        m.media_url,
        m.audio_duration_ms,
        m.reply_to_id,
        CASE
            WHEN rm.id IS NULL THEN NULL
            WHEN rm.is_deleted THEN 'Unsent message'
            WHEN rm.message_type = 'audio' THEN 'Voice message'
            WHEN rm.message_type = 'image' THEN 'Photo'
            ELSE left(rm.body, 80)
        END AS reply_preview,
        ru.username AS reply_sender_username,
        m.created_at
    FROM public.group_messages m
    JOIN public.users u ON u.id = m.sender_id
    LEFT JOIN public.group_messages rm ON rm.id = m.reply_to_id
    LEFT JOIN public.users ru ON ru.id = rm.sender_id
    WHERE m.group_id = p_group_id
      AND NOT coalesce(m.is_deleted, FALSE)
    ORDER BY m.created_at ASC
    LIMIT 200;
END;
$$;

DROP FUNCTION IF EXISTS public.send_group_message(TEXT, UUID, TEXT, TEXT, TEXT, BIGINT, UUID);
CREATE OR REPLACE FUNCTION public.send_group_message(
    p_session_token TEXT,
    p_group_id UUID,
    p_body TEXT DEFAULT '',
    p_message_type TEXT DEFAULT 'text',
    p_media_url TEXT DEFAULT NULL,
    p_audio_duration_ms BIGINT DEFAULT 0,
    p_reply_to_id UUID DEFAULT NULL
)
RETURNS TABLE(
    id UUID,
    group_id UUID,
    sender_id UUID,
    sender_username TEXT,
    sender_avatar_url TEXT,
    body TEXT,
    message_type TEXT,
    media_url TEXT,
    audio_duration_ms BIGINT,
    reply_to_id UUID,
    reply_preview TEXT,
    reply_sender_username TEXT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean_body TEXT := left(trim(coalesce(p_body, '')), 1000);
    v_clean_media TEXT := NULLIF(trim(coalesce(p_media_url, '')), '');
    v_type TEXT := CASE
        WHEN lower(coalesce(p_message_type, '')) IN ('text', 'image', 'audio') THEN lower(p_message_type)
        ELSE 'text'
    END;
    v_msg public.group_messages;
    v_reply_preview TEXT := NULL;
    v_reply_sender TEXT := NULL;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM public.group_members gm
        WHERE gm.group_id = p_group_id AND gm.user_id = v_user.id
    ) THEN
        RAISE EXCEPTION 'FORBIDDEN: You are not a member of this group.';
    END IF;

    IF v_clean_body = '' AND v_clean_media IS NULL THEN
        RAISE EXCEPTION 'EMPTY_MESSAGE: Enter a message.';
    END IF;

    INSERT INTO public.group_messages (group_id, sender_id, body, message_type, media_url, audio_duration_ms, reply_to_id)
    VALUES (p_group_id, v_user.id, v_clean_body, v_type, v_clean_media, GREATEST(0, coalesce(p_audio_duration_ms, 0)), p_reply_to_id)
    RETURNING * INTO v_msg;

    UPDATE public.group_members AS gm
    SET last_read_at = now()
    WHERE gm.group_id = p_group_id AND gm.user_id = v_user.id;

    IF p_reply_to_id IS NOT NULL THEN
        SELECT
            CASE
                WHEN rm.is_deleted THEN 'Unsent message'
                WHEN rm.message_type = 'audio' THEN 'Voice message'
                WHEN rm.message_type = 'image' THEN 'Photo'
                ELSE left(rm.body, 80)
            END,
            ru.username
        INTO v_reply_preview, v_reply_sender
        FROM public.group_messages rm
        JOIN public.users ru ON ru.id = rm.sender_id
        WHERE rm.id = p_reply_to_id;
    END IF;

    RETURN QUERY
    SELECT
        v_msg.id,
        v_msg.group_id,
        v_msg.sender_id,
        v_user.username,
        v_user.avatar_url,
        v_msg.body,
        v_msg.message_type,
        v_msg.media_url,
        v_msg.audio_duration_ms,
        v_msg.reply_to_id,
        v_reply_preview,
        v_reply_sender,
        v_msg.created_at;
END;
$$;

DROP FUNCTION IF EXISTS public.unsend_group_message(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.unsend_group_message(
    p_session_token TEXT,
    p_message_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_updated INT;
BEGIN
    UPDATE public.group_messages
    SET is_deleted = TRUE, body = '', media_url = NULL
    WHERE id = p_message_id AND sender_id = v_user.id;
    GET DIAGNOSTICS v_updated = ROW_COUNT;
    RETURN v_updated > 0;
END;
$$;

DROP FUNCTION IF EXISTS public.get_group_members(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.get_group_members(
    p_session_token TEXT,
    p_group_id UUID
)
RETURNS TABLE(
    user_id UUID,
    username TEXT,
    avatar_url TEXT,
    role TEXT,
    joined_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM public.group_members gm
        WHERE gm.group_id = p_group_id AND gm.user_id = v_user.id
    ) THEN
        RAISE EXCEPTION 'FORBIDDEN: You are not a member of this group.';
    END IF;

    RETURN QUERY
    SELECT
        gm.user_id,
        u.username,
        u.avatar_url,
        gm.role,
        gm.joined_at
    FROM public.group_members gm
    JOIN public.users u ON u.id = gm.user_id
    WHERE gm.group_id = p_group_id
    ORDER BY (gm.role = 'admin') DESC, gm.joined_at ASC;
END;
$$;

DROP FUNCTION IF EXISTS public.rename_group_chat(TEXT, UUID, TEXT);
CREATE OR REPLACE FUNCTION public.rename_group_chat(
    p_session_token TEXT,
    p_group_id UUID,
    p_name TEXT
)
RETURNS TEXT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_clean_name TEXT := left(trim(coalesce(p_name, '')), 60);
BEGIN
    IF char_length(v_clean_name) = 0 THEN
        RAISE EXCEPTION 'INVALID_GROUP_NAME: Enter a group name.';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM public.group_members gm
        WHERE gm.group_id = p_group_id AND gm.user_id = v_user.id
    ) THEN
        RAISE EXCEPTION 'FORBIDDEN: You are not a member of this group.';
    END IF;

    UPDATE public.group_chats SET name = v_clean_name WHERE id = p_group_id;
    INSERT INTO public.group_messages (group_id, sender_id, body, message_type)
    VALUES (p_group_id, v_user.id, '@' || v_user.username || ' renamed the group to ' || v_clean_name, 'system');
    RETURN v_clean_name;
END;
$$;

DROP FUNCTION IF EXISTS public.add_group_members(TEXT, UUID, UUID[]);
CREATE OR REPLACE FUNCTION public.add_group_members(
    p_session_token TEXT,
    p_group_id UUID,
    p_member_ids UUID[]
)
RETURNS INT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_member UUID;
    v_added INT := 0;
    v_member_username TEXT;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM public.group_members gm
        WHERE gm.group_id = p_group_id AND gm.user_id = v_user.id
    ) THEN
        RAISE EXCEPTION 'FORBIDDEN: You are not a member of this group.';
    END IF;

    IF p_member_ids IS NOT NULL THEN
        FOREACH v_member IN ARRAY p_member_ids LOOP
            SELECT u.username INTO v_member_username
            FROM public.users u
            WHERE u.id = v_member
              AND NOT coalesce(u.is_developer, FALSE)
              AND NOT coalesce(u.is_suspended, FALSE);

            IF v_member_username IS NOT NULL THEN
                INSERT INTO public.group_members (group_id, user_id, role, last_read_at)
                VALUES (p_group_id, v_member, 'member', now())
                ON CONFLICT DO NOTHING;
                IF FOUND THEN
                    v_added := v_added + 1;
                    INSERT INTO public.group_messages (group_id, sender_id, body, message_type)
                    VALUES (p_group_id, v_user.id, '@' || v_user.username || ' added @' || v_member_username, 'system');
                END IF;
            END IF;
        END LOOP;
    END IF;

    RETURN v_added;
END;
$$;

DROP FUNCTION IF EXISTS public.remove_group_member(TEXT, UUID, UUID);
CREATE OR REPLACE FUNCTION public.remove_group_member(
    p_session_token TEXT,
    p_group_id UUID,
    p_target_user_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_target_username TEXT;
    v_deleted INT;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM public.group_members gm
        WHERE gm.group_id = p_group_id AND gm.user_id = v_user.id AND gm.role = 'admin'
    ) THEN
        RAISE EXCEPTION 'FORBIDDEN: Only group admins can remove members.';
    END IF;

    IF p_target_user_id = v_user.id THEN
        RAISE EXCEPTION 'INVALID_ACTION: Use Leave Group to leave.';
    END IF;

    SELECT username INTO v_target_username FROM public.users WHERE id = p_target_user_id;

    DELETE FROM public.group_members
    WHERE group_id = p_group_id AND user_id = p_target_user_id;
    GET DIAGNOSTICS v_deleted = ROW_COUNT;

    IF v_deleted > 0 AND v_target_username IS NOT NULL THEN
        INSERT INTO public.group_messages (group_id, sender_id, body, message_type)
        VALUES (p_group_id, v_user.id, '@' || v_user.username || ' removed @' || v_target_username, 'system');
    END IF;

    RETURN v_deleted > 0;
END;
$$;

DROP FUNCTION IF EXISTS public.leave_group_chat(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.leave_group_chat(
    p_session_token TEXT,
    p_group_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_deleted INT;
    v_remaining INT;
    v_has_admin BOOLEAN;
    v_next_admin UUID;
BEGIN
    DELETE FROM public.group_members
    WHERE group_id = p_group_id AND user_id = v_user.id;
    GET DIAGNOSTICS v_deleted = ROW_COUNT;

    IF v_deleted = 0 THEN
        RETURN FALSE;
    END IF;

    SELECT count(*) INTO v_remaining FROM public.group_members WHERE group_id = p_group_id;
    IF v_remaining = 0 THEN
        DELETE FROM public.group_chats WHERE id = p_group_id;
        RETURN TRUE;
    END IF;

    INSERT INTO public.group_messages (group_id, sender_id, body, message_type)
    VALUES (p_group_id, v_user.id, '@' || v_user.username || ' left the group', 'system');

    SELECT EXISTS (
        SELECT 1 FROM public.group_members WHERE group_id = p_group_id AND role = 'admin'
    ) INTO v_has_admin;

    IF NOT v_has_admin THEN
        SELECT user_id INTO v_next_admin
        FROM public.group_members
        WHERE group_id = p_group_id
        ORDER BY joined_at ASC
        LIMIT 1;
        IF v_next_admin IS NOT NULL THEN
            UPDATE public.group_members SET role = 'admin'
            WHERE group_id = p_group_id AND user_id = v_next_admin;
        END IF;
    END IF;

    RETURN TRUE;
END;
$$;

-- 16. Voice & Video Calls (WebRTC Signaling Tables, RLS & Member-Gated RPCs)
CREATE TABLE IF NOT EXISTS public.call_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    scope TEXT NOT NULL CHECK (scope IN ('direct', 'group')),
    call_type TEXT NOT NULL CHECK (call_type IN ('audio', 'video')),
    caller_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    direct_recipient_id UUID REFERENCES public.users(id) ON DELETE CASCADE,
    group_id UUID REFERENCES public.group_chats(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'ringing' CHECK (status IN ('ringing', 'active', 'ended')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS call_sessions_status_idx ON public.call_sessions (status, created_at DESC);

CREATE TABLE IF NOT EXISTS public.call_participants (
    call_id UUID NOT NULL REFERENCES public.call_sessions(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    state TEXT NOT NULL DEFAULT 'ringing' CHECK (state IN ('ringing', 'joined', 'declined', 'left')),
    joined_at TIMESTAMPTZ,
    left_at TIMESTAMPTZ,
    PRIMARY KEY (call_id, user_id)
);

CREATE INDEX IF NOT EXISTS call_participants_user_state_idx ON public.call_participants (user_id, state);

CREATE TABLE IF NOT EXISTS public.call_signals (
    id BIGSERIAL PRIMARY KEY,
    call_id UUID NOT NULL REFERENCES public.call_sessions(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    target_id UUID REFERENCES public.users(id) ON DELETE CASCADE,
    signal_type TEXT NOT NULL CHECK (signal_type IN ('offer', 'answer', 'ice', 'bye')),
    payload TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS call_signals_call_id_idx ON public.call_signals (call_id, id ASC);

ALTER TABLE public.call_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.call_participants ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.call_signals ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.call_sessions, public.call_participants, public.call_signals FROM anon, authenticated;

DROP FUNCTION IF EXISTS public.start_call_session(TEXT, TEXT, TEXT, UUID, UUID);
CREATE OR REPLACE FUNCTION public.start_call_session(
    p_session_token TEXT,
    p_scope TEXT,
    p_call_type TEXT,
    p_recipient_id UUID DEFAULT NULL,
    p_group_id UUID DEFAULT NULL
)
RETURNS TABLE(
    call_id UUID,
    scope TEXT,
    call_type TEXT,
    caller_id UUID,
    caller_username TEXT,
    caller_avatar_url TEXT,
    group_id UUID,
    group_name TEXT,
    status TEXT,
    participant_count BIGINT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_scope TEXT := lower(trim(coalesce(p_scope, 'direct')));
    v_type TEXT := CASE WHEN lower(trim(coalesce(p_call_type, 'audio'))) = 'video' THEN 'video' ELSE 'audio' END;
    v_call_id UUID;
    v_group_name TEXT := NULL;
    v_cnt BIGINT := 1;
BEGIN
    -- Auto-expire stale ringing calls older than 90 seconds
    UPDATE public.call_sessions AS cs
    SET status = 'ended', ended_at = now()
    WHERE cs.status = 'ringing' AND cs.created_at < now() - interval '90 seconds';

    IF v_scope = 'direct' THEN
        IF p_recipient_id IS NULL OR p_recipient_id = v_user.id THEN
            RAISE EXCEPTION 'INVALID_CALL: Choose a valid user to call.';
        END IF;
        IF EXISTS (
            SELECT 1 FROM public.blocks b
            WHERE (b.blocker_id = v_user.id AND b.blocked_id = p_recipient_id)
               OR (b.blocker_id = p_recipient_id AND b.blocked_id = v_user.id)
        ) THEN
            RAISE EXCEPTION 'BLOCKED: Cannot call this user.';
        END IF;

        INSERT INTO public.call_sessions (scope, call_type, caller_id, direct_recipient_id, status)
        VALUES ('direct', v_type, v_user.id, p_recipient_id, 'ringing')
        RETURNING id INTO v_call_id;

        INSERT INTO public.call_participants (call_id, user_id, state, joined_at)
        VALUES (v_call_id, v_user.id, 'joined', now());
        INSERT INTO public.call_participants (call_id, user_id, state)
        VALUES (v_call_id, p_recipient_id, 'ringing');
    ELSIF v_scope = 'group' THEN
        IF p_group_id IS NULL OR NOT EXISTS (
            SELECT 1 FROM public.group_members gm
            WHERE gm.group_id = p_group_id AND gm.user_id = v_user.id
        ) THEN
            RAISE EXCEPTION 'FORBIDDEN: You are not a member of this group.';
        END IF;

        SELECT g.name INTO v_group_name FROM public.group_chats g WHERE g.id = p_group_id;

        -- If there is already a live call in this group, join it instead of duplicating
        SELECT cs.id INTO v_call_id
        FROM public.call_sessions cs
        WHERE cs.group_id = p_group_id AND cs.status IN ('ringing', 'active')
        ORDER BY cs.created_at DESC
        LIMIT 1;

        IF v_call_id IS NULL THEN
            INSERT INTO public.call_sessions (scope, call_type, caller_id, group_id, status)
            VALUES ('group', v_type, v_user.id, p_group_id, 'ringing')
            RETURNING id INTO v_call_id;

            INSERT INTO public.call_participants (call_id, user_id, state, joined_at)
            SELECT v_call_id, gm.user_id, CASE WHEN gm.user_id = v_user.id THEN 'joined' ELSE 'ringing' END,
                   CASE WHEN gm.user_id = v_user.id THEN now() ELSE NULL END
            FROM public.group_members gm
            WHERE gm.group_id = p_group_id
            ON CONFLICT DO NOTHING;
        ELSE
            INSERT INTO public.call_participants (call_id, user_id, state, joined_at)
            VALUES (v_call_id, v_user.id, 'joined', now())
            ON CONFLICT (call_id, user_id) DO UPDATE SET state = 'joined', joined_at = now(), left_at = NULL;
            UPDATE public.call_sessions AS cs SET status = 'active' WHERE cs.id = v_call_id;
        END IF;
    ELSE
        RAISE EXCEPTION 'INVALID_SCOPE: Unsupported call scope.';
    END IF;

    SELECT count(*) INTO v_cnt FROM public.call_participants cp WHERE cp.call_id = v_call_id AND cp.state = 'joined';

    RETURN QUERY
    SELECT
        cs.id,
        cs.scope,
        cs.call_type,
        cs.caller_id,
        u.username,
        u.avatar_url,
        cs.group_id,
        v_group_name,
        cs.status,
        v_cnt,
        cs.created_at
    FROM public.call_sessions cs
    JOIN public.users u ON u.id = cs.caller_id
    WHERE cs.id = v_call_id;
END;
$$;

DROP FUNCTION IF EXISTS public.get_incoming_and_active_calls(TEXT);
CREATE OR REPLACE FUNCTION public.get_incoming_and_active_calls(p_session_token TEXT)
RETURNS TABLE(
    call_id UUID,
    scope TEXT,
    call_type TEXT,
    caller_id UUID,
    caller_username TEXT,
    caller_avatar_url TEXT,
    group_id UUID,
    group_name TEXT,
    status TEXT,
    my_state TEXT,
    participant_count BIGINT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    UPDATE public.call_sessions AS cs
    SET status = 'ended', ended_at = now()
    WHERE cs.status = 'ringing' AND cs.created_at < now() - interval '90 seconds';

    RETURN QUERY
    SELECT
        cs.id AS call_id,
        cs.scope,
        cs.call_type,
        cs.caller_id,
        u.username AS caller_username,
        u.avatar_url AS caller_avatar_url,
        cs.group_id,
        g.name AS group_name,
        cs.status,
        coalesce(cp.state, 'ringing') AS my_state,
        (SELECT count(*) FROM public.call_participants cp2 WHERE cp2.call_id = cs.id AND cp2.state = 'joined') AS participant_count,
        cs.created_at
    FROM public.call_sessions cs
    JOIN public.users u ON u.id = cs.caller_id
    LEFT JOIN public.group_chats g ON g.id = cs.group_id
    LEFT JOIN public.call_participants cp ON cp.call_id = cs.id AND cp.user_id = v_user.id
    WHERE cs.status IN ('ringing', 'active')
      AND (
          (cp.user_id = v_user.id AND cp.state IN ('ringing', 'joined'))
          OR (
              cs.scope = 'direct'
              AND cs.direct_recipient_id = v_user.id
              AND coalesce(cp.state, 'ringing') IN ('ringing', 'joined')
          )
          OR (
              cs.scope = 'group'
              AND EXISTS (
                  SELECT 1 FROM public.group_members gm
                  WHERE gm.group_id = cs.group_id AND gm.user_id = v_user.id
              )
              AND coalesce(cp.state, 'ringing') NOT IN ('declined', 'left')
          )
      )
    ORDER BY cs.created_at DESC
    LIMIT 10;
END;
$$;

DROP FUNCTION IF EXISTS public.respond_to_call(TEXT, UUID, BOOLEAN);
CREATE OR REPLACE FUNCTION public.respond_to_call(
    p_session_token TEXT,
    p_call_id UUID,
    p_accept BOOLEAN
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_call public.call_sessions;
BEGIN
    SELECT * INTO v_call FROM public.call_sessions cs WHERE cs.id = p_call_id;
    IF NOT FOUND OR v_call.status = 'ended' THEN
        RETURN FALSE;
    END IF;

    IF v_call.scope = 'direct' THEN
        IF v_call.direct_recipient_id <> v_user.id AND v_call.caller_id <> v_user.id THEN
            RAISE EXCEPTION 'FORBIDDEN: Not a participant of this call.';
        END IF;
    ELSE
        IF NOT EXISTS (
            SELECT 1 FROM public.group_members gm
            WHERE gm.group_id = v_call.group_id AND gm.user_id = v_user.id
        ) THEN
            RAISE EXCEPTION 'FORBIDDEN: Not a member of this group.';
        END IF;
    END IF;

    IF p_accept THEN
        INSERT INTO public.call_participants (call_id, user_id, state, joined_at)
        VALUES (p_call_id, v_user.id, 'joined', now())
        ON CONFLICT (call_id, user_id) DO UPDATE SET state = 'joined', joined_at = now(), left_at = NULL;

        UPDATE public.call_sessions AS cs SET status = 'active' WHERE cs.id = p_call_id;
    ELSE
        INSERT INTO public.call_participants (call_id, user_id, state, left_at)
        VALUES (p_call_id, v_user.id, 'declined', now())
        ON CONFLICT (call_id, user_id) DO UPDATE SET state = 'declined', left_at = now();

        IF v_call.scope = 'direct' THEN
            UPDATE public.call_sessions AS cs SET status = 'ended', ended_at = now() WHERE cs.id = p_call_id;
        END IF;
    END IF;

    RETURN TRUE;
END;
$$;

DROP FUNCTION IF EXISTS public.end_or_leave_call(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.end_or_leave_call(
    p_session_token TEXT,
    p_call_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_call public.call_sessions;
    v_active_left INT;
BEGIN
    SELECT * INTO v_call FROM public.call_sessions cs WHERE cs.id = p_call_id;
    IF NOT FOUND THEN
        RETURN FALSE;
    END IF;

    UPDATE public.call_participants AS cp
    SET state = 'left', left_at = now()
    WHERE cp.call_id = p_call_id AND cp.user_id = v_user.id;

    INSERT INTO public.call_signals (call_id, sender_id, target_id, signal_type, payload)
    VALUES (p_call_id, v_user.id, NULL, 'bye', '{}');

    IF v_call.scope = 'direct' THEN
        UPDATE public.call_sessions AS cs SET status = 'ended', ended_at = now() WHERE cs.id = p_call_id;
    ELSE
        SELECT count(*) INTO v_active_left
        FROM public.call_participants cp
        WHERE cp.call_id = p_call_id AND cp.state = 'joined';

        IF v_active_left = 0 THEN
            UPDATE public.call_sessions AS cs SET status = 'ended', ended_at = now() WHERE cs.id = p_call_id;
        END IF;
    END IF;

    RETURN TRUE;
END;
$$;

DROP FUNCTION IF EXISTS public.send_call_signal(TEXT, UUID, UUID, TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.send_call_signal(
    p_session_token TEXT,
    p_call_id UUID,
    p_target_id UUID,
    p_signal_type TEXT,
    p_payload TEXT
)
RETURNS BIGINT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
    v_signal_id BIGINT;
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM public.call_participants cp
        WHERE cp.call_id = p_call_id AND cp.user_id = v_user.id
    ) THEN
        RAISE EXCEPTION 'FORBIDDEN: Not a participant of this call.';
    END IF;

    INSERT INTO public.call_signals (call_id, sender_id, target_id, signal_type, payload)
    VALUES (p_call_id, v_user.id, p_target_id, lower(trim(p_signal_type)), coalesce(p_payload, '{}'))
    RETURNING id INTO v_signal_id;

    RETURN v_signal_id;
END;
$$;

DROP FUNCTION IF EXISTS public.poll_call_signals(TEXT, UUID, BIGINT);
CREATE OR REPLACE FUNCTION public.poll_call_signals(
    p_session_token TEXT,
    p_call_id UUID,
    p_after_id BIGINT DEFAULT 0
)
RETURNS TABLE(
    id BIGINT,
    sender_id UUID,
    sender_username TEXT,
    target_id UUID,
    signal_type TEXT,
    payload TEXT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM public.call_participants cp
        WHERE cp.call_id = p_call_id AND cp.user_id = v_user.id
    ) THEN
        RAISE EXCEPTION 'FORBIDDEN: Not a participant of this call.';
    END IF;

    RETURN QUERY
    SELECT
        s.id,
        s.sender_id,
        u.username AS sender_username,
        s.target_id,
        s.signal_type,
        s.payload,
        s.created_at
    FROM public.call_signals s
    JOIN public.users u ON u.id = s.sender_id
    WHERE s.call_id = p_call_id
      AND s.id > coalesce(p_after_id, 0)
      AND s.sender_id <> v_user.id
      AND (s.target_id IS NULL OR s.target_id = v_user.id)
    ORDER BY s.id ASC
    LIMIT 100;
END;
$$;

DROP FUNCTION IF EXISTS public.get_call_state(TEXT, UUID);
CREATE OR REPLACE FUNCTION public.get_call_state(
    p_session_token TEXT,
    p_call_id UUID
)
RETURNS TABLE(
    call_status TEXT,
    user_id UUID,
    username TEXT,
    avatar_url TEXT,
    state TEXT
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
#variable_conflict use_column
DECLARE
    v_user public.users := public._resolve_session_user(p_session_token);
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM public.call_participants cp
        WHERE cp.call_id = p_call_id AND cp.user_id = v_user.id
    ) THEN
        RAISE EXCEPTION 'FORBIDDEN: Not a participant of this call.';
    END IF;

    RETURN QUERY
    SELECT
        cs.status AS call_status,
        cp.user_id,
        u.username,
        u.avatar_url,
        cp.state
    FROM public.call_sessions cs
    JOIN public.call_participants cp ON cp.call_id = cs.id
    JOIN public.users u ON u.id = cp.user_id
    WHERE cs.id = p_call_id
    ORDER BY (cp.state = 'joined') DESC, cp.joined_at ASC NULLS LAST;
END;
$$;

-- 14. Execute Grants
GRANT EXECUTE ON FUNCTION public.claim_username(TEXT, TEXT, TEXT, TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.login_username(TEXT, TEXT, TEXT, TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.logout_session(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.register_session_device(TEXT, TEXT, TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_connected_devices(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.revoke_user_session(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.revoke_other_sessions(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.change_own_pin(TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.delete_own_account(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.update_own_bio(TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.update_own_avatar(TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.update_own_username(TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.create_user_post(TEXT, TEXT, TEXT, TEXT, BIGINT, REAL, TEXT, TEXT, BOOLEAN, JSONB) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.update_own_post(TEXT, UUID, TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.delete_own_post(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.toggle_post_like(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.add_post_comment(TEXT, UUID, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.delete_own_comment(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.toggle_save_post(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_my_saved_post_ids(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.create_story(TEXT, TEXT, TEXT, TEXT, BIGINT, TEXT, BOOLEAN, BOOLEAN) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_active_stories(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.mark_story_viewed(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.delete_own_story(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.send_direct_message(TEXT, UUID, TEXT, UUID, TEXT, TEXT, BIGINT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_dm_conversations(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_dm_messages(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.react_to_dm(TEXT, UUID, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.unsend_dm(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.upsert_user_note(TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_active_notes(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_my_notifications(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.mark_notifications_read(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.toggle_follow_user(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.set_account_privacy(TEXT, BOOLEAN) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_pending_follow_requests(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_my_sent_follow_request_ids(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.respond_follow_request(TEXT, UUID, BOOLEAN) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.toggle_close_friend(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_my_close_friends(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.set_post_archived(TEXT, UUID, BOOLEAN) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_my_archived_posts(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_visible_feed_posts(TEXT, INT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_discover_posts(TEXT, INT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_explore_trending_posts(TEXT, INT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_visible_user_posts(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_visible_post_by_id(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.block_target_user(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.unblock_target_user(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_my_blocked_users(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.report_content(TEXT, UUID, UUID, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.search_profiles(TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_active_storage_profiles(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.report_storage_profile_usage(TEXT, UUID, BIGINT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.mark_storage_profile_full(TEXT, UUID, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_developer_claim_status() TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.claim_developer_account(TEXT, TEXT, TEXT, TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.login_developer_account(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.dev_get_all_users(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.dev_get_recent_comments(TEXT, INT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.dev_get_reports(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.dev_set_user_suspended(TEXT, UUID, BOOLEAN) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.dev_delete_user_account(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.create_group_chat(TEXT, TEXT, UUID[]) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_group_conversations(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_group_messages(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.send_group_message(TEXT, UUID, TEXT, TEXT, TEXT, BIGINT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.unsend_group_message(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_group_members(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.rename_group_chat(TEXT, UUID, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.add_group_members(TEXT, UUID, UUID[]) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.remove_group_member(TEXT, UUID, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.leave_group_chat(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.start_call_session(TEXT, TEXT, TEXT, UUID, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_incoming_and_active_calls(TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.respond_to_call(TEXT, UUID, BOOLEAN) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.end_or_leave_call(TEXT, UUID) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.send_call_signal(TEXT, UUID, UUID, TEXT, TEXT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.poll_call_signals(TEXT, UUID, BIGINT) TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.get_call_state(TEXT, UUID) TO anon, authenticated;

-- 15. Zero-PII Realtime Signal Table & Database Listener Trigger for 1-on-1 DMs
-- Private message bodies stay strictly behind SECURITY DEFINER RPCs on public.direct_messages;
-- this lightweight metadata table broadcasts Postgres Changes notifications to Realtime listeners.
CREATE TABLE IF NOT EXISTS public.dm_realtime_signals (
    id BIGSERIAL PRIMARY KEY,
    event_type TEXT NOT NULL CHECK (event_type IN ('message', 'read', 'reaction', 'unsend')),
    sender_id UUID NOT NULL,
    recipient_id UUID NOT NULL,
    message_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_dm_realtime_signals_recipient ON public.dm_realtime_signals (recipient_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_dm_realtime_signals_sender ON public.dm_realtime_signals (sender_id, created_at DESC);

ALTER TABLE public.dm_realtime_signals ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.dm_realtime_signals FROM anon, authenticated;
GRANT SELECT ON public.dm_realtime_signals TO anon, authenticated;

DROP POLICY IF EXISTS "dm_realtime_signals_select_all" ON public.dm_realtime_signals;
CREATE POLICY "dm_realtime_signals_select_all"
    ON public.dm_realtime_signals
    FOR SELECT
    TO anon, authenticated
    USING (true);

CREATE OR REPLACE FUNCTION public._emit_dm_realtime_signal()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        INSERT INTO public.dm_realtime_signals (event_type, sender_id, recipient_id, message_id)
        VALUES ('message', NEW.sender_id, NEW.recipient_id, NEW.id);
    ELSIF TG_OP = 'UPDATE' THEN
        IF NEW.is_read IS DISTINCT FROM OLD.is_read AND NEW.is_read = TRUE THEN
            INSERT INTO public.dm_realtime_signals (event_type, sender_id, recipient_id, message_id)
            VALUES ('read', NEW.sender_id, NEW.recipient_id, NEW.id);
        ELSIF NEW.reaction IS DISTINCT FROM OLD.reaction THEN
            INSERT INTO public.dm_realtime_signals (event_type, sender_id, recipient_id, message_id)
            VALUES ('reaction', NEW.sender_id, NEW.recipient_id, NEW.id);
        END IF;
    ELSIF TG_OP = 'DELETE' THEN
        INSERT INTO public.dm_realtime_signals (event_type, sender_id, recipient_id, message_id)
        VALUES ('unsend', OLD.sender_id, OLD.recipient_id, OLD.id);
    END IF;

    -- Keep signal table compact by pruning signals older than 6 hours
    DELETE FROM public.dm_realtime_signals
    WHERE created_at < now() - interval '6 hours';

    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_direct_messages_realtime_signal ON public.direct_messages;
CREATE TRIGGER trg_direct_messages_realtime_signal
    AFTER INSERT OR UPDATE OR DELETE ON public.direct_messages
    FOR EACH ROW
    EXECUTE FUNCTION public._emit_dm_realtime_signal();

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_publication WHERE pubname = 'supabase_realtime') THEN
        IF NOT EXISTS (
            SELECT 1
            FROM pg_publication_tables
            WHERE pubname = 'supabase_realtime'
              AND schemaname = 'public'
              AND tablename = 'dm_realtime_signals'
        ) THEN
            ALTER PUBLICATION supabase_realtime ADD TABLE public.dm_realtime_signals;
        END IF;
    END IF;
END;
$$;

-- 16. Firebase Cloud Messaging (FCM) Device Token Registry & Push Outbox Trigger
-- Stores per-user FCM registration tokens synced from Android and queues push payloads
-- whenever someone likes a post, leaves a comment, or follows a profile.
CREATE TABLE IF NOT EXISTS public.user_push_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.users(id) ON DELETE CASCADE,
    device_id TEXT NOT NULL,
    fcm_token TEXT NOT NULL,
    platform TEXT NOT NULL DEFAULT 'android',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (user_id, device_id)
);

CREATE INDEX IF NOT EXISTS idx_user_push_tokens_user_id ON public.user_push_tokens (user_id, updated_at DESC);

ALTER TABLE public.user_push_tokens ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.user_push_tokens FROM anon, authenticated;

CREATE OR REPLACE FUNCTION public.register_fcm_token(
    p_session_token TEXT,
    p_fcm_token TEXT,
    p_device_id TEXT,
    p_platform TEXT DEFAULT 'android'
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_user_id UUID;
BEGIN
    v_user_id := public._require_session_user(p_session_token);
    IF p_fcm_token IS NULL OR length(trim(p_fcm_token)) < 8 THEN
        RETURN FALSE;
    END IF;
    IF p_device_id IS NULL OR length(trim(p_device_id)) < 4 THEN
        RETURN FALSE;
    END IF;

    DELETE FROM public.user_push_tokens
    WHERE fcm_token = trim(p_fcm_token)
      AND user_id <> v_user_id;

    INSERT INTO public.user_push_tokens (user_id, device_id, fcm_token, platform, updated_at)
    VALUES (
        v_user_id,
        trim(p_device_id),
        trim(p_fcm_token),
        COALESCE(NULLIF(trim(p_platform), ''), 'android'),
        now()
    )
    ON CONFLICT (user_id, device_id) DO UPDATE
    SET fcm_token = EXCLUDED.fcm_token,
        platform = EXCLUDED.platform,
        updated_at = now();

    RETURN TRUE;
END;
$$;

GRANT EXECUTE ON FUNCTION public.register_fcm_token(TEXT, TEXT, TEXT, TEXT) TO anon, authenticated;

CREATE TABLE IF NOT EXISTS public.fcm_dispatch_outbox (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    notification_id UUID,
    recipient_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    actor_username TEXT NOT NULL,
    notification_type TEXT NOT NULL CHECK (notification_type IN ('like', 'comment', 'follow', 'follow_request')),
    post_id UUID,
    message TEXT NOT NULL DEFAULT '',
    target_tokens TEXT[] NOT NULL DEFAULT '{}'::TEXT[],
    status TEXT NOT NULL DEFAULT 'pending',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE public.fcm_dispatch_outbox ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.fcm_dispatch_outbox FROM anon, authenticated;

CREATE OR REPLACE FUNCTION public._enqueue_fcm_push_notification()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, extensions
AS $$
DECLARE
    v_actor_username TEXT;
    v_tokens TEXT[];
BEGIN
    IF NEW.recipient_id = NEW.actor_id THEN
        RETURN NEW;
    END IF;

    SELECT ARRAY_AGG(fcm_token ORDER BY updated_at DESC)
    INTO v_tokens
    FROM public.user_push_tokens
    WHERE user_id = NEW.recipient_id;

    IF v_tokens IS NULL OR array_length(v_tokens, 1) IS NULL THEN
        RETURN NEW;
    END IF;

    SELECT username INTO v_actor_username FROM public.users WHERE id = NEW.actor_id;

    INSERT INTO public.fcm_dispatch_outbox (
        notification_id,
        recipient_id,
        actor_id,
        actor_username,
        notification_type,
        post_id,
        message,
        target_tokens
    )
    VALUES (
        NEW.id,
        NEW.recipient_id,
        NEW.actor_id,
        COALESCE(v_actor_username, 'someone'),
        NEW.type,
        NEW.post_id,
        COALESCE(NEW.message, ''),
        v_tokens
    );

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notifications_enqueue_fcm ON public.notifications;
CREATE TRIGGER trg_notifications_enqueue_fcm
    AFTER INSERT ON public.notifications
    FOR EACH ROW
    EXECUTE FUNCTION public._enqueue_fcm_push_notification();

