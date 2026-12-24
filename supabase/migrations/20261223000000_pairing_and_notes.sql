create table public.profiles (
    id uuid primary key references auth.users on delete cascade,
    display_name text not null check (char_length(display_name) between 1 and 40)
);

create table public.couples (
    id uuid primary key default gen_random_uuid(),
    created_at timestamptz not null default now()
);

-- user_id is the key, so nobody can be in two couples.
create table public.couple_members (
    user_id uuid primary key references public.profiles on delete cascade,
    couple_id uuid not null references public.couples on delete cascade
);
create index on public.couple_members (couple_id);

create table public.invites (
    created_by uuid primary key references public.profiles on delete cascade,
    code text not null unique,
    expires_at timestamptz not null
);

-- The picture of a note is stored in the "notes" bucket as <couple_id>/<id>.webp.
create table public.notes (
    id uuid primary key,
    couple_id uuid not null references public.couples on delete cascade,
    sender_id uuid not null references public.profiles on delete cascade,
    created_at timestamptz not null default now(),
    on_widget_at timestamptz,
    opened_at timestamptz
);
create index on public.notes (couple_id, created_at desc);

create table public.devices (
    push_token text primary key,
    user_id uuid not null references public.profiles on delete cascade
);
create index on public.devices (user_id);

alter table public.profiles enable row level security;
alter table public.couples enable row level security;
alter table public.couple_members enable row level security;
alter table public.invites enable row level security;
alter table public.notes enable row level security;
alter table public.devices enable row level security;

-- Runs as owner, because a policy on couple_members can't query couple_members itself.
create function public.my_couple_id() returns uuid
language sql stable security definer set search_path = ''
as $$ select couple_id from public.couple_members where user_id = auth.uid() $$;

create function public.create_invite() returns text
language plpgsql security definer set search_path = ''
as $$
declare
    new_code text := upper(left(gen_random_uuid()::text, 8));
begin
    if public.my_couple_id() is not null then
        raise exception 'already_paired';
    end if;
    insert into public.invites (created_by, code, expires_at)
    values (auth.uid(), new_code, now() + interval '1 day')
    on conflict (created_by) do update set code = excluded.code, expires_at = excluded.expires_at;
    return new_code;
end $$;

create function public.join_couple(invite_code text) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
    inviter uuid;
    new_couple uuid;
begin
    -- Deleting the invite first means two people can't use the same code.
    delete from public.invites
    where code = upper(trim(invite_code)) and expires_at > now()
    returning created_by into inviter;

    if inviter is null then
        raise exception 'invalid_code';
    end if;
    if inviter = auth.uid() then
        raise exception 'own_code';
    end if;
    if exists (select 1 from public.couple_members where user_id in (inviter, auth.uid())) then
        raise exception 'already_paired';
    end if;

    insert into public.couples default values returning id into new_couple;
    insert into public.couple_members (user_id, couple_id) values (inviter, new_couple), (auth.uid(), new_couple);
    delete from public.invites where created_by = auth.uid();
    return new_couple;
end $$;

create function public.mark_on_widget(note_id uuid) returns void
language sql security definer set search_path = ''
as $$
    update public.notes set on_widget_at = coalesce(on_widget_at, now())
    where id = note_id and couple_id = public.my_couple_id() and sender_id <> auth.uid()
$$;

create function public.mark_opened(note_id uuid) returns void
language sql security definer set search_path = ''
as $$
    update public.notes set opened_at = coalesce(opened_at, now())
    where id = note_id and couple_id = public.my_couple_id() and sender_id <> auth.uid()
$$;

-- A phone keeps its push token when someone else signs in on it.
create function public.register_device(token text) returns void
language sql security definer set search_path = ''
as $$
    insert into public.devices (push_token, user_id) values (token, auth.uid())
    on conflict (push_token) do update set user_id = excluded.user_id
$$;

create policy "read own and partner profile" on public.profiles for select to authenticated
    using (id = (select auth.uid()) or id in (select user_id from public.couple_members where couple_id = (select public.my_couple_id())));
create policy "create own profile" on public.profiles for insert to authenticated
    with check (id = (select auth.uid()));
create policy "change own profile" on public.profiles for update to authenticated
    using (id = (select auth.uid())) with check (id = (select auth.uid()));
create policy "read own couple" on public.couple_members for select to authenticated
    using (couple_id = (select public.my_couple_id()));
create policy "read couple notes" on public.notes for select to authenticated
    using (couple_id = (select public.my_couple_id()));
create policy "send to own couple" on public.notes for insert to authenticated
    with check (sender_id = (select auth.uid()) and couple_id = (select public.my_couple_id()));

revoke all on public.profiles, public.couples, public.couple_members, public.invites, public.notes, public.devices
    from anon, authenticated;
grant select, insert, update on public.profiles to authenticated;
grant select on public.couple_members, public.notes to authenticated;
-- Only these columns, so a sender can't fake the time or the delivery status.
grant insert (id, couple_id, sender_id) on public.notes to authenticated;

revoke execute on function public.my_couple_id(), public.create_invite(), public.join_couple(text),
    public.mark_on_widget(uuid), public.mark_opened(uuid), public.register_device(text) from public, anon;
grant execute on function public.my_couple_id(), public.create_invite(), public.join_couple(text),
    public.mark_on_widget(uuid), public.mark_opened(uuid), public.register_device(text) to authenticated;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('notes', 'notes', false, 2097152, array['image/webp']);

create policy "read couple pictures" on storage.objects for select to authenticated
    using (bucket_id = 'notes' and (storage.foldername(name))[1] = (select public.my_couple_id())::text);
create policy "add couple pictures" on storage.objects for insert to authenticated
    with check (bucket_id = 'notes' and (storage.foldername(name))[1] = (select public.my_couple_id())::text);
