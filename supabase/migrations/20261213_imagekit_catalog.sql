-- Optional ImageKit mirror metadata. Existing private Supabase images are unchanged.
begin;
alter table public.clothing_library
  add column imagekit_file_id text unique,
  add column imagekit_path text unique,
  add constraint imagekit_mirror_pair check ((imagekit_file_id is null) = (imagekit_path is null));
commit;
