-- Removes both people, so each can pair again. Their notes stay stored, but neither can reach them here any more.
create function public.unpair() returns void
language sql security definer set search_path = ''
as $$ delete from public.couple_members where couple_id = public.my_couple_id() $$;
revoke execute on function public.unpair() from public, anon;
grant execute on function public.unpair() to authenticated;
