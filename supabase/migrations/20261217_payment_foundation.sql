-- IMPLEMENTATION REQUIRED: apply in a staging Supabase project before enabling billing.
begin;
create table public.prolens_play_purchases (
 token_hash text primary key check(token_hash ~ '^[a-f0-9]{64}$'),
 user_id uuid not null references auth.users(id) on delete restrict,
 product_id text not null,
 credits bigint not null check(credits>0),
 order_id text,
 test_purchase boolean not null,
 created_at timestamptz not null default now()
);
alter table public.prolens_play_purchases enable row level security;
revoke all on public.prolens_play_purchases from public,anon,authenticated;
grant select,insert on public.prolens_play_purchases to service_role;
-- Only trusted payment verification backend can call this atomic, idempotent function.
create function public.prolens_grant_play_purchase(p_user uuid,p_hash text,p_product text,p_quantity integer,p_order text,p_test boolean,p_consumed boolean)
returns boolean language plpgsql security invoker set search_path='' as $$
declare units bigint; old public.prolens_play_purchases%rowtype;
begin
 units:=case p_product when 'prolens_credits_100' then 100 when 'prolens_credits_500' then 500 when 'prolens_credits_1000' then 1000 when 'prolens_credits_5000' then 5000 when 'prolens_credits_10000' then 10000 else null end;
 if units is null or p_quantity is distinct from 1 or p_test is distinct from true then return false; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_hash,0));
 select * into old from public.prolens_play_purchases where token_hash=p_hash;
 if found then return old.user_id=p_user and old.product_id=p_product and old.credits=units and old.test_purchase=p_test; end if;
 if p_consumed is distinct from false then return false; end if;
 insert into public.prolens_play_purchases(token_hash,user_id,product_id,credits,order_id,test_purchase) values(p_hash,p_user,p_product,units,p_order,p_test);
 insert into public.prolens_wallets(user_id,balance) values(p_user,units) on conflict(user_id) do update set balance=public.prolens_wallets.balance+excluded.balance;
 insert into public.prolens_wallet_transactions(user_id,amount,kind) values(p_user,units,'purchase');
 return true;
end; $$;
revoke execute on function public.prolens_grant_play_purchase(uuid,text,text,integer,text,boolean,boolean) from public,anon,authenticated;
grant execute on function public.prolens_grant_play_purchase(uuid,text,text,integer,text,boolean,boolean) to service_role;
-- Future earnings: informational ledger foundation, no deposits, conversions or payout writes exposed.
create table public.prolens_creator_earnings (
 id uuid primary key default gen_random_uuid(),
 user_id uuid not null references auth.users(id) on delete restrict,
 source_ref text not null unique,
 amount_fils bigint not null check(amount_fils>0),
 currency text not null default 'AED' check(currency='AED'),
 status text not null default 'pending' check(status in ('pending','available','reversed')),
 created_at timestamptz not null default now()
);
alter table public.prolens_creator_earnings enable row level security;
revoke all on public.prolens_creator_earnings from public,anon,authenticated;
grant select on public.prolens_creator_earnings to authenticated;
grant select,insert,update on public.prolens_creator_earnings to service_role;
create policy "own creator earnings" on public.prolens_creator_earnings for select to authenticated using(user_id=(select auth.uid()));
commit;
