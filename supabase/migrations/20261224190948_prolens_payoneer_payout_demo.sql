-- Synthetic payout pilot, wholly separate from AI credits and real payable earnings.
create table public.prolens_payout_demo_accounts (
 user_id uuid primary key references auth.users(id) on delete restrict,
 test_limit_cents bigint not null check(test_limit_cents between 0 and 100000),
 created_at timestamptz not null default now()
);
create table public.prolens_payout_demo_requests (
 id uuid primary key,
 user_id uuid not null references public.prolens_payout_demo_accounts(user_id) on delete restrict,
 amount_cents bigint not null check(amount_cents between 100 and 100000),
 status text not null default 'requested' check(status in ('requested','simulated_paid','simulated_rejected')),
 created_at timestamptz not null default now(),
 reviewed_at timestamptz
);
create index prolens_payout_demo_user_date on public.prolens_payout_demo_requests(user_id,created_at desc);
alter table public.prolens_payout_demo_accounts enable row level security;
alter table public.prolens_payout_demo_requests enable row level security;
revoke all on public.prolens_payout_demo_accounts,public.prolens_payout_demo_requests from public,anon,authenticated;
grant select,insert,update on public.prolens_payout_demo_accounts,public.prolens_payout_demo_requests to service_role;

create function public.prolens_payout_demo_summary(p_user uuid)
returns jsonb language plpgsql security invoker set search_path='' as $$
declare lim bigint; used bigint; pending bigint; recent jsonb;
begin
 select test_limit_cents into lim from public.prolens_payout_demo_accounts where user_id=p_user;
 if not found then return null; end if;
 select coalesce(sum(amount_cents) filter(where status in ('requested','simulated_paid')),0),
 coalesce(sum(amount_cents) filter(where status='requested'),0) into used,pending
 from public.prolens_payout_demo_requests where user_id=p_user;
 select coalesce(jsonb_agg(to_jsonb(r) order by r.created_at desc),'[]'::jsonb) into recent
 from (select id,amount_cents,status,created_at,reviewed_at from public.prolens_payout_demo_requests where user_id=p_user order by created_at desc limit 30) r;
 return jsonb_build_object('demo_only',true,'currency','USD','available_cents',lim-used,'reserved_cents',pending,'requests',recent);
end; $$;

create function public.prolens_payout_demo_request(p_user uuid,p_request uuid,p_amount bigint)
returns boolean language plpgsql security invoker set search_path='' as $$
declare lim bigint; spent bigint; old public.prolens_payout_demo_requests%rowtype;
begin
 if p_request is null or p_amount is null or p_amount not between 100 and 100000 then return false; end if;
 select test_limit_cents into lim from public.prolens_payout_demo_accounts where user_id=p_user for update;
 if not found then return false; end if;
 select * into old from public.prolens_payout_demo_requests where id=p_request;
 if found then return old.user_id=p_user and old.amount_cents=p_amount; end if;
 select coalesce(sum(amount_cents),0) into spent from public.prolens_payout_demo_requests where user_id=p_user and status in ('requested','simulated_paid');
 if lim-spent<p_amount then return false; end if;
 insert into public.prolens_payout_demo_requests(id,user_id,amount_cents) values(p_request,p_user,p_amount) on conflict do nothing;
 if not found then
  select * into old from public.prolens_payout_demo_requests where id=p_request;
  return found and old.user_id=p_user and old.amount_cents=p_amount;
 end if;
 return true;
end; $$;

create function public.prolens_payout_demo_review(p_user uuid,p_request uuid,p_approve boolean)
returns boolean language plpgsql security invoker set search_path='' as $$
declare previous text; next_status text;
begin
 if p_approve is null then return false; end if;
 perform 1 from public.prolens_payout_demo_accounts where user_id=p_user for update;
 if not found then return false; end if;
 select status into previous from public.prolens_payout_demo_requests where id=p_request and user_id=p_user for update;
 if not found then return false; end if;
 next_status:=case when p_approve then 'simulated_paid' else 'simulated_rejected' end;
 if previous=next_status then return true; end if;
 if previous<>'requested' then return false; end if;
 update public.prolens_payout_demo_requests set status=next_status,reviewed_at=now() where id=p_request and user_id=p_user;
 return true;
end; $$;
revoke execute on function public.prolens_payout_demo_summary(uuid),public.prolens_payout_demo_request(uuid,uuid,bigint),public.prolens_payout_demo_review(uuid,uuid,boolean) from public,anon,authenticated;
grant execute on function public.prolens_payout_demo_summary(uuid),public.prolens_payout_demo_request(uuid,uuid,bigint),public.prolens_payout_demo_review(uuid,uuid,boolean) to service_role;
