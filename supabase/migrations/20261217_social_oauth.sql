-- Apply in a dedicated staging project before configuring social OAuth.
begin;
create table public.prolens_social_oauth_states(
 user_id uuid not null references auth.users(id) on delete cascade,
 provider text not null check(provider in ('tiktok','instagram','facebook')),
 state_hash text not null unique check(state_hash ~ '^[a-f0-9]{64}$'),
 expires_at timestamptz not null,
 claimed boolean not null default false,
 primary key(user_id,provider)
);
create table public.prolens_social_connections(
 user_id uuid not null references auth.users(id) on delete cascade,
 provider text not null check(provider in ('tiktok','instagram','facebook')),
 external_id text not null,
 display_name text not null,
 scopes text not null,
 encrypted_tokens text not null,
 expires_at timestamptz not null,
 linked_at timestamptz not null default now(),
 primary key(user_id,provider)
);
alter table public.prolens_social_oauth_states enable row level security;
alter table public.prolens_social_connections enable row level security;
revoke all on public.prolens_social_oauth_states,public.prolens_social_connections from public,anon,authenticated;
grant select,insert,update,delete on public.prolens_social_oauth_states,public.prolens_social_connections to service_role;
-- Commit only a claimed, unexpired, still-current OAuth state. Supabase transaction serializes against cancellation.
create function public.prolens_finish_social_link(p_user uuid,p_provider text,p_state text,p_external text,p_name text,p_scopes text,p_cipher text,p_expiry timestamptz)
returns boolean language plpgsql security invoker set search_path='' as $$
begin
 delete from public.prolens_social_oauth_states where user_id=p_user and provider=p_provider and state_hash=p_state and claimed and expires_at>now();
 if not found then return false; end if;
 insert into public.prolens_social_connections(user_id,provider,external_id,display_name,scopes,encrypted_tokens,expires_at)
 values(p_user,p_provider,p_external,p_name,p_scopes,p_cipher,p_expiry)
 on conflict(user_id,provider) do nothing;
 if not found then return false; end if;
 return true;
end; $$;
revoke execute on function public.prolens_finish_social_link(uuid,text,text,text,text,text,text,timestamptz) from public,anon,authenticated;
grant execute on function public.prolens_finish_social_link(uuid,text,text,text,text,text,text,timestamptz) to service_role;
commit;
