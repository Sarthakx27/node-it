-- A video is stored in the "videos" bucket as <couple_id>/<note id>.mp4. What was drawn on it
-- is stored in the "notes" bucket as <couple_id>/<note id>-overlay.webp.
alter table public.notes add column has_video boolean not null default false;
grant insert (has_video) on public.notes to authenticated;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('videos', 'videos', false, 10485760, array['video/mp4']);

create policy "read couple videos" on storage.objects for select to authenticated
    using (bucket_id = 'videos' and (storage.foldername(name))[1] = (select public.my_couple_id())::text);
create policy "add couple videos" on storage.objects for insert to authenticated
    with check (bucket_id = 'videos' and (storage.foldername(name))[1] = (select public.my_couple_id())::text);
