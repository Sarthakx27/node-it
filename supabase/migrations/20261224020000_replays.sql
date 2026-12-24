-- The drawing steps of a note are stored in the "replays" bucket as <couple_id>/<note id>.zip.
alter table public.notes add column has_replay boolean not null default false;
grant insert (has_replay) on public.notes to authenticated;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('replays', 'replays', false, 2097152, array['application/zip']);

create policy "read couple replays" on storage.objects for select to authenticated
    using (bucket_id = 'replays' and (storage.foldername(name))[1] = (select public.my_couple_id())::text);
create policy "add couple replays" on storage.objects for insert to authenticated
    with check (bucket_id = 'replays' and (storage.foldername(name))[1] = (select public.my_couple_id())::text);
