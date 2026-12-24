-- LICENSE TEST DATABASE ONLY. Never apply to production.
-- No paid credits or real-money earnings are granted by subscriptions.
begin;
alter table public.clothing_access add column if not exists play_test_managed boolean not null default false;
create table public.prolens_play_subscription_tests(
 token_hash text primary key check(token_hash ~ '^[a-f0-9]{64}$'),
 user_id uuid not null references auth.users(id) on delete cascade,
 base_plan text not null check(base_plan in ('monthly','annual')),
 state text not null check(state in ('SUBSCRIPTION_STATE_ACTIVE','SUBSCRIPTION_STATE_IN_GRACE_PERIOD','SUBSCRIPTION_STATE_CANCELED','SUBSCRIPTION_STATE_PENDING','SUBSCRIPTION_STATE_PAUSED','SUBSCRIPTION_STATE_ON_HOLD','SUBSCRIPTION_STATE_EXPIRED','SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED')),
 expiry timestamptz not null, observed_at timestamptz not null, superseded boolean not null default false
);
create index on public.prolens_play_subscription_tests(user_id,expiry);
alter table public.prolens_play_subscription_tests enable row level security;
revoke all on public.prolens_play_subscription_tests from public,anon,authenticated;
grant select,insert,update,delete on public.prolens_play_subscription_tests to service_role;
create function public.prolens_sync_play_subscription_test(
 p_user uuid,p_hash text,p_base text,p_state text,p_expiry timestamptz,p_observed timestamptz,p_linked text
) returns jsonb language plpgsql security invoker set search_path='' as $$
declare expiry_at timestamptz; updated int; old_user uuid;
begin
 if p_user is null or p_hash is null or p_hash !~ '^[a-f0-9]{64}$' or p_hash=p_linked or p_observed is null
    or p_observed>now()+interval '1 minute' or p_expiry is null
    or p_linked is not null and p_linked !~ '^[a-f0-9]{64}$' then
  return jsonb_build_object('accepted',false);
 end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_user::text,94341));
 if exists(select 1 from public.prolens_play_subscription_tests where token_hash=p_hash and (user_id<>p_user or superseded or observed_at>p_observed)) then
  return jsonb_build_object('accepted',false);
 end if;
 if p_linked is not null then
  select user_id into old_user from public.prolens_play_subscription_tests where token_hash=p_linked;
  if old_user is not null and old_user<>p_user then return jsonb_build_object('accepted',false); end if;
 end if;
 insert into public.prolens_play_subscription_tests(token_hash,user_id,base_plan,state,expiry,observed_at)
 values(p_hash,p_user,p_base,p_state,p_expiry,p_observed)
 on conflict(token_hash) do update set state=excluded.state,base_plan=excluded.base_plan,expiry=excluded.expiry,observed_at=excluded.observed_at
 where prolens_play_subscription_tests.user_id=p_user and not prolens_play_subscription_tests.superseded
       and prolens_play_subscription_tests.observed_at<=p_observed;
 get diagnostics updated=row_count;
 if updated<>1 then return jsonb_build_object('accepted',false); end if;
 if p_linked is not null then
  insert into public.prolens_play_subscription_tests(token_hash,user_id,base_plan,state,expiry,observed_at,superseded)
  values(p_linked,p_user,p_base,'SUBSCRIPTION_STATE_EXPIRED',now(),p_observed,true)
  on conflict(token_hash) do update set superseded=true
  where prolens_play_subscription_tests.user_id=p_user;
  get diagnostics updated=row_count;
  if updated<>1 then raise exception 'Linked subscription conflict'; end if;
 end if;
 select max(expiry) into expiry_at from public.prolens_play_subscription_tests
 where user_id=p_user and not superseded and expiry>now()
 and state in ('SUBSCRIPTION_STATE_ACTIVE','SUBSCRIPTION_STATE_IN_GRACE_PERIOD','SUBSCRIPTION_STATE_CANCELED');
 -- Preserve pre-existing manual/admin entitlements; only manage test-owned membership rows.
 if expiry_at is null then
  delete from public.clothing_access where user_id=p_user and play_test_managed;
 else
  insert into public.clothing_access(user_id,paid_until,play_test_managed) values(p_user,expiry_at,true)
  on conflict(user_id) do update set paid_until=excluded.paid_until,play_test_managed=true
  where clothing_access.play_test_managed or clothing_access.paid_until<=now();
 end if;
 return jsonb_build_object('accepted',true,'active',expiry_at is not null,'paid_until',expiry_at);
end;
$$;
revoke all on function public.prolens_sync_play_subscription_test(uuid,text,text,text,timestamptz,timestamptz,text) from public,anon,authenticated;
grant execute on function public.prolens_sync_play_subscription_test(uuid,text,text,text,timestamptz,timestamptz,text) to service_role;
commit;
