-- Staging only: apply after 20261217_filter_licenses.sql. Existing licenses are not charged again.
begin;
alter table public.prolens_wallet_transactions drop constraint prolens_wallet_transactions_kind_check;
alter table public.prolens_wallet_transactions add constraint prolens_wallet_transactions_kind_check check(kind in ('purchase','grant','generation','refund','filter_license'));
create or replace function public.prolens_buy_filter(p_user uuid,p_filter text,p_expected bigint)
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
 insert into public.prolens_wallet_transactions(user_id,amount,kind) values(p_user,-cost,'filter_license');
 return true;
end; $$;

revoke execute on function public.prolens_buy_filter(uuid,text,bigint) from public,anon,authenticated;
grant execute on function public.prolens_buy_filter(uuid,text,bigint) to service_role;
commit;
