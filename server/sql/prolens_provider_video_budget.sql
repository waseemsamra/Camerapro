-- Shared estimated AI video budget, across Railway replicas and all accounts.
-- Amounts are USD thousandths. Keep failed/unknown charges conservative.
create table public.prolens_provider_video_budget (
  job_id uuid primary key references public.prolens_video_jobs(id) on delete restrict,
  amount_milli_usd integer not null check (amount_milli_usd between 1 and 1000000),
  reserved_at timestamptz not null default now(),
  released_at timestamptz
);
alter table public.prolens_provider_video_budget enable row level security;
revoke all on public.prolens_provider_video_budget from public,anon,authenticated;
grant select,insert,update on public.prolens_provider_video_budget to service_role;
create index prolens_provider_video_budget_active_time on public.prolens_provider_video_budget(reserved_at) where released_at is null;

create function public.prolens_reserve_provider_video_budget(p_job uuid,p_cost_milli integer,p_day_limit_milli integer,p_month_limit_milli integer)
returns text language plpgsql security invoker set search_path='' as $$
declare day_start timestamptz; month_start timestamptz; day_used bigint; month_used bigint;
begin
  if p_job is null or p_cost_milli is null or p_cost_milli not between 1 and 1000000
     or p_day_limit_milli is null or p_day_limit_milli not between 0 and 100000000
     or p_month_limit_milli is null or p_month_limit_milli not between 0 and 1000000000
     or p_day_limit_milli>p_month_limit_milli then return 'blocked'; end if;
  -- A single transaction-level advisory lock serializes all budget reservations and releases.
  perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended('prolens-provider-video-budget-v1',0));
  if exists(select 1 from public.prolens_provider_video_budget where job_id=p_job) then return 'existing'; end if;
  if not exists(select 1 from public.prolens_video_jobs where id=p_job and status='submitting') then return 'blocked'; end if;
  day_start=pg_catalog.date_trunc('day',now() at time zone 'UTC') at time zone 'UTC';
  month_start=pg_catalog.date_trunc('month',now() at time zone 'UTC') at time zone 'UTC';
  select coalesce(sum(amount_milli_usd) filter(where reserved_at>=day_start),0),coalesce(sum(amount_milli_usd),0)
    into day_used,month_used from public.prolens_provider_video_budget where released_at is null and reserved_at>=month_start;
  if day_used+p_cost_milli>p_day_limit_milli or month_used+p_cost_milli>p_month_limit_milli then return 'blocked'; end if;
  insert into public.prolens_provider_video_budget(job_id,amount_milli_usd) values(p_job,p_cost_milli);
  return 'reserved';
end; $$;
revoke all on function public.prolens_reserve_provider_video_budget(uuid,integer,integer,integer) from public,anon,authenticated;
grant execute on function public.prolens_reserve_provider_video_budget(uuid,integer,integer,integer) to service_role;

create function public.prolens_release_provider_video_budget(p_job uuid)
returns void language plpgsql security invoker set search_path='' as $$
begin
  perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended('prolens-provider-video-budget-v1',0));
  update public.prolens_provider_video_budget set released_at=now() where job_id=p_job and released_at is null
     and exists(select 1 from public.prolens_video_jobs where id=p_job and status in ('submitting','failed') and provider_request_id is null);
end; $$;
revoke all on function public.prolens_release_provider_video_budget(uuid) from public,anon,authenticated;
grant execute on function public.prolens_release_provider_video_budget(uuid) to service_role;
