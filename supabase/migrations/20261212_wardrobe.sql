-- Apply once in Supabase SQL editor or via migrations before enabling Railway.
begin;
create table public.clothing_access(user_id uuid primary key references auth.users(id) on delete cascade, paid_until timestamptz not null);
create table public.prolens_wallets(user_id uuid primary key references auth.users(id) on delete cascade, balance bigint not null default 0 check(balance>=0));
create table public.clothing_library(
 id uuid primary key default gen_random_uuid(), owner_id uuid not null references auth.users(id) on delete cascade,
 name text not null check(char_length(name) between 1 and 80), category text not null check(category in ('Casual','Luxury','Formal','Party wear','Traditional','Abaya','Streetwear','Sportswear','Accessories','Other')),
 image_path text not null unique, sharing_requested boolean not null default false, rights_confirmed boolean not null default false, approved boolean not null default false,
 created_at timestamptz not null default now(), check(split_part(image_path,'/',1)=owner_id::text), check(not sharing_requested or rights_confirmed),check(not approved or (sharing_requested and rights_confirmed))
);
create table public.wardrobe_generations(id uuid primary key,user_id uuid not null references auth.users(id) on delete cascade,outfit_id uuid references public.clothing_library(id) on delete set null,outfit_name text not null,status text not null check(status in ('pending','completed','failed')),credits integer not null check(credits>0),created_at timestamptz not null default now(),finished_at timestamptz);
create table public.prolens_wallet_transactions(id uuid primary key default gen_random_uuid(),user_id uuid not null references auth.users(id) on delete cascade,generation_id uuid references public.wardrobe_generations(id) on delete set null,amount bigint not null check(amount<>0),kind text not null check(kind in ('purchase','grant','generation','refund')),created_at timestamptz not null default now(),unique(generation_id,kind));
create index on public.clothing_library(owner_id,created_at desc);
create index on public.clothing_library(category,created_at desc) where approved;
create index on public.wardrobe_generations(user_id,created_at desc);
create index on public.prolens_wallet_transactions(user_id,created_at desc);
alter table public.clothing_access enable row level security;
alter table public.prolens_wallets enable row level security;
alter table public.clothing_library enable row level security;
alter table public.wardrobe_generations enable row level security;
alter table public.prolens_wallet_transactions enable row level security;
revoke all on public.clothing_access,public.prolens_wallets,public.clothing_library,public.wardrobe_generations,public.prolens_wallet_transactions from anon,authenticated;
grant select on public.clothing_access,public.prolens_wallets,public.clothing_library,public.wardrobe_generations,public.prolens_wallet_transactions to authenticated;
grant all on public.clothing_access,public.prolens_wallets,public.clothing_library,public.wardrobe_generations,public.prolens_wallet_transactions to service_role;
create policy "own membership" on public.clothing_access for select to authenticated using(user_id=(select auth.uid()));
create policy "own wallet" on public.prolens_wallets for select to authenticated using(user_id=(select auth.uid()));
create policy "own generations" on public.wardrobe_generations for select to authenticated using(user_id=(select auth.uid()));
create policy "own transactions" on public.prolens_wallet_transactions for select to authenticated using(user_id=(select auth.uid()));
create policy "own or eligible shared outfits" on public.clothing_library for select to authenticated using(owner_id=(select auth.uid()) or (approved and exists(select 1 from public.clothing_access a where a.user_id=(select auth.uid()) and a.paid_until>now())));
insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types) values('clothing-library','clothing-library',false,3145728,array['image/jpeg']) on conflict(id) do nothing;
create policy "read visible garment image" on storage.objects for select to authenticated using(bucket_id='clothing-library' and exists(select 1 from public.clothing_library c where c.image_path=storage.objects.name));
-- Only the trusted Railway backend may create files, set entitlements, approve sharing or adjust balances.
create function public.prolens_reserve_wardrobe(p_user uuid,p_generation uuid,p_outfit uuid,p_name text,p_cost integer) returns boolean language plpgsql security invoker set search_path='' as $$
begin
 if p_cost<=0 or not exists(select 1 from public.clothing_access where user_id=p_user and paid_until>now()) then return false; end if;
 if not exists(select 1 from public.clothing_library where id=p_outfit and (owner_id=p_user or approved)) then return false; end if;
 update public.prolens_wallets set balance=balance-p_cost where user_id=p_user and balance>=p_cost;
 if not found then return false; end if;
 insert into public.wardrobe_generations(id,user_id,outfit_id,outfit_name,status,credits) values(p_generation,p_user,p_outfit,p_name,'pending',p_cost);
 insert into public.prolens_wallet_transactions(user_id,generation_id,amount,kind) values(p_user,p_generation,-p_cost,'generation');
 return true;
end; $$;
create function public.prolens_finish_wardrobe(p_generation uuid,p_success boolean) returns void language plpgsql security invoker set search_path='' as $$
declare g public.wardrobe_generations%rowtype;
begin
 select * into g from public.wardrobe_generations where id=p_generation for update;
 if not found or g.status<>'pending' then return; end if;
 update public.wardrobe_generations set status=case when p_success then 'completed' else 'failed' end,finished_at=now() where id=p_generation;
 if not p_success then
  update public.prolens_wallets set balance=balance+g.credits where user_id=g.user_id;
  insert into public.prolens_wallet_transactions(user_id,generation_id,amount,kind) values(g.user_id,p_generation,g.credits,'refund');
 end if;
end; $$;
revoke execute on function public.prolens_reserve_wardrobe(uuid,uuid,uuid,text,integer),public.prolens_finish_wardrobe(uuid,boolean) from public,anon,authenticated;
grant execute on function public.prolens_reserve_wardrobe(uuid,uuid,uuid,text,integer),public.prolens_finish_wardrobe(uuid,boolean) to service_role;
commit;
