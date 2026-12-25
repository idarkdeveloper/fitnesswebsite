-- "Delete my account" in the apps. Signed-in people may call this, and it only ever deletes the caller:
-- the sign-in (all its sessions go with it), the synced copy, its older copies and the allowlist entry.
create function public.delete_my_account() returns void
  language plpgsql security definer set search_path = '' as $$
declare
  me uuid := auth.uid();
begin
  if me is null then
    raise exception 'not signed in' using errcode = '42501';
  end if;
  delete from public.allowed_emails a using auth.users u where u.id = me and a.email = lower(u.email);
  delete from auth.users where id = me;      -- sync_doc and private.sync_doc_history go with it (on delete cascade)
end $$;
revoke all on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;
