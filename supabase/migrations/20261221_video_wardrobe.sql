-- Requires wardrobe + marketplace license migrations. Additive, feature stays off until configured.
begin;
create table public.prolens_video_jobs (
 id uuid primary key references public.wardrobe_generations(id) on delete cascade,
 user_id uuid not null references auth.users(id) on delete cascade,
 outfit_name text not null,
 credits integer not null check(credits>0),
 duration_ms integer not null check(duration_ms between 3000 and 30000),
 resolution text not null check(resolution in ('720p','1080p')),
 scene text not null check(scene in ('original','luxury_cafe','executive','rooftop')),
 status text not null check(status in ('submitting','submission_unknown','queued','processing','completed','failed')),
 provider_request_id text unique,
 result_url text,
 created_at timestamptz not null default now(),
 finished_at timestamptz,
 last_checked_at timestamptz,
 check(status not in ('queued','processing','completed') or provider_request_id is not null),
 check(status<>'completed' or result_url is not null)
);
create index prolens_video_jobs_pending_idx on public.prolens_video_jobs(last_checked_at) where status in ('queued','processing');
create index prolens_video_jobs_owner_idx on public.prolens_video_jobs(user_id,created_at desc);
alter table public.prolens_video_jobs enable row level security;
revoke all on public.prolens_video_jobs from public,anon,authenticated;
grant all on public.prolens_video_jobs to service_role;

create function public.prolens_reserve_video(p_user uuid,p_job uuid,p_outfit uuid,p_name text,p_cost integer,p_ms integer,p_resolution text,p_scene text)
returns text language plpgsql security invoker set search_path='' as $$
begin
 if p_user is null or p_job is null or p_cost is null or p_cost not between 1 and 300000
 or p_ms is null or p_ms not between 3000 and 30000 or p_resolution is null or p_resolution not in ('720p','1080p')
 or p_scene is null or p_scene not in ('original','luxury_cafe','executive','rooftop') or p_name is null or char_length(p_name) not between 1 and 80 then return 'denied'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_job::text,3));
 if exists(select 1 from public.prolens_video_jobs where id=p_job and user_id=p_user) then return 'existing'; end if;
 if exists(select 1 from public.wardrobe_generations where id=p_job) then return 'denied'; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_user::text,4));
 if (select count(*) from public.prolens_video_jobs where user_id=p_user and status in ('submitting','submission_unknown','queued','processing'))>=2 then return 'denied'; end if;
 if p_outfit is not null then
  -- Existing wardrobe reservation also enforces paid membership and marketplace licenses.
  if public.prolens_reserve_wardrobe(p_user,p_job,p_outfit,p_name,p_cost) is not true then return 'denied'; end if;
 else
  if not exists(select 1 from public.clothing_access where user_id=p_user and paid_until>now()) then return 'denied'; end if;
  update public.prolens_wallets set balance=balance-p_cost where user_id=p_user and balance>=p_cost;
  if not found then return 'denied'; end if;
  insert into public.wardrobe_generations(id,user_id,outfit_id,outfit_name,status,credits) values(p_job,p_user,null,p_name,'pending',p_cost);
  insert into public.prolens_wallet_transactions(user_id,generation_id,amount,kind) values(p_user,p_job,-p_cost,'generation');
 end if;
 insert into public.prolens_video_jobs(id,user_id,outfit_name,credits,duration_ms,resolution,scene,status) values(p_job,p_user,p_name,p_cost,p_ms,p_resolution,p_scene,'submitting');
 return 'reserved';
end; $$;

create function public.prolens_finish_video(p_user uuid,p_job uuid,p_success boolean,p_url text)
returns void language plpgsql security invoker set search_path='' as $$
declare j public.prolens_video_jobs%rowtype;
begin
 select * into j from public.prolens_video_jobs where id=p_job and user_id=p_user for update;
 if not found or j.status in ('completed','failed') then return; end if;
 if p_success is null then raise exception 'Missing terminal status'; end if;
 if p_success and (p_url is null or p_url not like 'https://%.fal.media/%' or j.provider_request_id is null) then raise exception 'Invalid video result'; end if;
 perform public.prolens_finish_wardrobe(p_job,p_success);
 update public.prolens_video_jobs set status=case when p_success then 'completed' else 'failed' end,result_url=case when p_success then p_url else null end,finished_at=now() where id=p_job;
end; $$;
revoke execute on function public.prolens_reserve_video(uuid,uuid,uuid,text,integer,integer,text,text),public.prolens_finish_video(uuid,uuid,boolean,text) from public,anon,authenticated;
grant execute on function public.prolens_reserve_video(uuid,uuid,uuid,text,integer,integer,text,text),public.prolens_finish_video(uuid,uuid,boolean,text) to service_role;
commit;
