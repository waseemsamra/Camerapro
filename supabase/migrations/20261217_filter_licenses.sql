-- Staging only; all 24 existing free looks remain available.
begin;
create table public.prolens_filter_licenses(
 user_id uuid not null references auth.users(id) on delete restrict,
 filter_id text not null check(filter_id in ('silk','amber','noir','pearl','azure','rose')),
 credits bigint not null check(credits>0),
 created_at timestamptz not null default now(),
 primary key(user_id,filter_id)
);
alter table public.prolens_filter_licenses enable row level security;
revoke all on public.prolens_filter_licenses from public,anon,authenticated;
grant select on public.prolens_filter_licenses to authenticated;
grant select,insert on public.prolens_filter_licenses to service_role;
create policy "own filter licenses" on public.prolens_filter_licenses for select to authenticated using(user_id=(select auth.uid()));
create function public.prolens_buy_filter(p_user uuid,p_filter text,p_expected bigint)
returns boolean language plpgsql security invoker set search_path='' as $$
declare cost bigint;
begin
 cost:=case p_filter when 'silk' then 20 when 'amber' then 20 when 'noir' then 30 when 'pearl' then 20 when 'azure' then 20 when 'rose' then 30 else null end;
 if p_user is null or cost is null or p_expected is distinct from cost then return false; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_user::text||':'||p_filter,2));
 if exists(select 1 from public.prolens_filter_licenses where user_id=p_user and filter_id=p_filter) then return true; end if;
 update public.prolens_wallets set balance=balance-cost where user_id=p_user and balance>=cost;
 if not found then return false; end if;
 insert into public.prolens_filter_licenses(user_id,filter_id,credits) values(p_user,p_filter,cost);
 return true;
end; $$;
revoke execute on function public.prolens_buy_filter(uuid,text,bigint) from public,anon,authenticated;
grant execute on function public.prolens_buy_filter(uuid,text,bigint) to service_role;
commit;
