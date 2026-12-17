-- Staging only: ensure a marketplace-priced outfit requires a purchased license
-- before reserving generation credits. Existing free shared catalog items are unchanged.
begin;
create or replace function public.prolens_reserve_wardrobe(p_user uuid,p_generation uuid,p_outfit uuid,p_name text,p_cost integer)
returns boolean language plpgsql security invoker set search_path='' as $$
declare garment public.clothing_library%rowtype;
begin
 if p_cost is null or p_cost<=0 or not exists(select 1 from public.clothing_access where user_id=p_user and paid_until>now()) then return false; end if;
 select * into garment from public.clothing_library where id=p_outfit for share;
 if not found or not (garment.owner_id=p_user or garment.approved) then return false; end if;
 -- Serialize pricing changes against generation checks. Preserve existing licenses on delisting.
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_outfit::text,1));
 if garment.owner_id<>p_user and exists(select 1 from public.prolens_market_listings where outfit_id=p_outfit)
 and not exists(select 1 from public.prolens_market_events where sender_id=p_user and outfit_id=p_outfit and kind='outfit_license') then return false; end if;
 update public.prolens_wallets set balance=balance-p_cost where user_id=p_user and balance>=p_cost;
 if not found then return false; end if;
 insert into public.wardrobe_generations(id,user_id,outfit_id,outfit_name,status,credits) values(p_generation,p_user,p_outfit,p_name,'pending',p_cost);
 insert into public.prolens_wallet_transactions(user_id,generation_id,amount,kind) values(p_user,p_generation,-p_cost,'generation');
 return true;
end; $$;
-- Same lock for listing publication/price changes.
create or replace function public.prolens_set_market_price(p_user uuid,p_outfit uuid,p_price bigint,p_active boolean)
returns boolean language plpgsql security invoker set search_path='' as $$
begin
 if p_price is null or p_price not between 1 and 100000 or p_active is null then return false; end if;
 perform id from public.clothing_library where id=p_outfit and owner_id=p_user and approved and rights_confirmed for share;
 if not found then return false; end if;
 perform pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(p_outfit::text,1));
 insert into public.prolens_market_listings(outfit_id,seller_id,price_credits,active) values(p_outfit,p_user,p_price,p_active)
 on conflict(outfit_id) do update set price_credits=excluded.price_credits,active=excluded.active,updated_at=now() where public.prolens_market_listings.seller_id=p_user;
 return found;
end; $$;
revoke execute on function public.prolens_reserve_wardrobe(uuid,uuid,uuid,text,integer),public.prolens_set_market_price(uuid,uuid,bigint,boolean) from public,anon,authenticated;
grant execute on function public.prolens_reserve_wardrobe(uuid,uuid,uuid,text,integer),public.prolens_set_market_price(uuid,uuid,bigint,boolean) to service_role;
commit;
