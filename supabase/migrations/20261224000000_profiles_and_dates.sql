-- avatar is a path in the "avatars" bucket. partner_label is what this person calls their partner.
alter table public.profiles
    add column avatar text check (char_length(avatar) <= 200),
    add column partner_label text check (char_length(partner_label) between 1 and 30);

alter table public.couples add column since date;

create policy "read own couple details" on public.couples for select to authenticated
    using (id = (select public.my_couple_id()));
grant select on public.couples to authenticated;

create function public.set_since(new_since date) returns void
language sql security definer set search_path = ''
as $$ update public.couples set since = new_since where id = public.my_couple_id() $$;
revoke execute on function public.set_since(date) from public, anon;
grant execute on function public.set_since(date) to authenticated;

-- Pictures are stored as <user_id>/<random id>.webp.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('avatars', 'avatars', false, 524288, array['image/webp']);

-- The profiles table only shows your own and your partner's row, so this follows the same rule.
create policy "read own and partner avatar" on storage.objects for select to authenticated
    using (bucket_id = 'avatars' and (storage.foldername(name))[1] in (select id::text from public.profiles));
create policy "add own avatar" on storage.objects for insert to authenticated
    with check (bucket_id = 'avatars' and (storage.foldername(name))[1] = (select auth.uid())::text);
