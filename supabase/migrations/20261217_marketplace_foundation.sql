-- IMPLEMENTATION REQUIRED: staging only. Do not apply to production until
-- Play policy, credit provenance, fraud, rights and refund design are approved.
begin;
create table public.prolens_market_listings(
 outfit_id uuid primary key references public.clothing_library(id) on delete restrict,
 seller_id uuid not null references auth.users(id) on delete restrict,
 price_credits bigint not null check(price_credits between 1 and 100000),
 active boolean not null default true, updated_at timestamptz not null default now()
);
create table public.prolens_market_events(
 request_id uuid primary key, sender_id uuid not null references auth.users(id) on delete restrict,
 receiver_id uuid not null references auth.users(id) on delete restrict,
 kind text not null check(kind in ('transfer','outfit_license')),
 outfit_id uuid references public.clothing_library(id) on delete restrict,
 amount bigint not null check(amount between 1 and 100000),
 created_at timestamptz not null default now(),
 check(sender_id<>receiver_id),
 check((kind='transfer' and outfit_id is null) or (kind='outfit_license' and outfit_id is not null))
);
create unique index prolens_one_outfit_license on public.prolens_market_events(sender_id,outfit_id) where kind='outfit_license';
alter table public.prolens_market_listings enable row level security;
alter table public.prolens_market_events enable row level security;
revoke all on public.prolens_market_listings,public.prolens_market_events from public,anon,authenticated;
grant select on public.prolens_market_listings,public.prolens_market_events to authenticated;
grant select,insert,update on public.prolens_market_listings to service_role;
grant select,insert on public.prolens_market_events to service_role;
create policy "visible approved listings" on public.prolens_market_listings for select to authenticated using(seller_id=(select auth.uid()) or (active and exists(select 1 from public.clothing_library c where c.id=outfit_id and c.approved and c.rights_confirmed)));
create policy "own market events" on public.prolens_market_events for select to authenticated using(sender_id=(select auth.uid()) or receiver_id=(select auth.uid()));
-- Seller identity and listing approval are verified by the database, not the client.
create function public.prolens_set_market_price(p_user uuid,p_outfit uuid,p_price bigint,p_active boolean)
returns boolean language plpgsql security invoker set search_path='' as $$
begin
 if p_price is null or p_price not between 1 and 100000 or p_active is null then return false; end if;
 if not exists(select 1 from public.clothing_library where id=p_outfit and owner_id=p_user and approved and rights_confirmed) then return false; end if;
 insert into public.prolens_market_listings(outfit_id,seller_id,price_credits,active) values(p_outfit,p_user,p_price,p_active)
 on conflict(outfit_id) do update set price_credits=excluded.price_credits,active=excluded.active,updated_at=now() where public.prolens_market_listings.seller_id=p_user;
 return found;
end; $$;
-- Only trusted staging backend may invoke. No external cash or conversion.
-- Deterministic wallet lock ordering prevents reciprocal-transfer deadlocks.
create function public.prolens_market_move(p_sender uuid,p_receiver uuid,p_amount bigint,p_request uuid,p_outfit uuid default null)
returns boolean language plpgsql security invoker set search_path='' as $$
declare previous public.prolens_market_events%rowtype; listing public.prolens_market_listings%rowtype; operation text;
begin
 if p_sender is null or p_receiver is null or p_sender=p_receiver or p_request is null or p_amount is null or p_amount not between 1 and 100000 then return false; end if;
 operation:=case when p_outfit is null then 'transfer' else 'outfit_license' end;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_request::text,0));
 select * into previous from public.prolens_market_events where request_id=p_request;
 if found then return previous.sender_id=p_sender and previous.receiver_id=p_receiver and previous.amount=p_amount and previous.outfit_id is not distinct from p_outfit and previous.kind=operation; end if;
 if p_outfit is not null then
  select * into listing from public.prolens_market_listings where outfit_id=p_outfit for update;
  if not found or not listing.active or listing.seller_id<>p_receiver or listing.price_credits<>p_amount then return false; end if;
  if not exists(select 1 from public.clothing_library where id=p_outfit and owner_id=p_receiver and approved and rights_confirmed) then return false; end if;
  if exists(select 1 from public.prolens_market_events where sender_id=p_sender and outfit_id=p_outfit and kind='outfit_license') then return false; end if;
 end if;
 if not exists(select 1 from auth.users where id=p_receiver) then return false; end if;
 insert into public.prolens_wallets(user_id,balance) values(p_sender,0),(p_receiver,0) on conflict(user_id) do nothing;
 perform user_id from public.prolens_wallets where user_id in(p_sender,p_receiver) order by user_id for update;
 update public.prolens_wallets set balance=balance-p_amount where user_id=p_sender and balance>=p_amount;
 if not found then return false; end if;
 update public.prolens_wallets set balance=balance+p_amount where user_id=p_receiver;
 insert into public.prolens_market_events(request_id,sender_id,receiver_id,kind,outfit_id,amount) values(p_request,p_sender,p_receiver,operation,p_outfit,p_amount);
 return true;
end; $$;
revoke execute on function public.prolens_set_market_price(uuid,uuid,bigint,boolean),public.prolens_market_move(uuid,uuid,bigint,uuid,uuid) from public,anon,authenticated;
grant execute on function public.prolens_set_market_price(uuid,uuid,bigint,boolean),public.prolens_market_move(uuid,uuid,bigint,uuid,uuid) to service_role;
commit;
