create table public.messages (
    id uuid primary key,
    couple_id uuid not null references public.couples on delete cascade,
    sender_id uuid not null references public.profiles on delete cascade,
    body text not null check (char_length(body) between 1 and 500),
    created_at timestamptz not null default now()
);
create index on public.messages (couple_id, created_at desc);
alter table public.messages enable row level security;

create policy "read couple messages" on public.messages for select to authenticated
    using (couple_id = (select public.my_couple_id()));
create policy "send message to own couple" on public.messages for insert to authenticated
    with check (sender_id = (select auth.uid()) and couple_id = (select public.my_couple_id()));

revoke all on public.messages from anon, authenticated;
grant select on public.messages to authenticated;
-- Only these columns, so a sender can't fake the time.
grant insert (id, couple_id, sender_id, body) on public.messages to authenticated;
