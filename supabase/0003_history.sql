-- Older copies of the synced document, so a bad save can be undone (the free plan has no backups).
-- Kept per account: the last 20 replaced copies, plus the last one of each day for 30 days.
-- Clients can't reach the table. Deleting the cloud copy or the account deletes its history too.
-- To bring a copy back, see "Bring back an older cloud copy" in docs/SUPABASE_SETUP.md.
create table private.sync_doc_history (
  user_id  uuid        not null references public.sync_doc (user_id) on delete cascade,
  version  integer     not null,
  doc      jsonb       not null,
  saved_at timestamptz not null,          -- when this copy was saved, not when it was replaced
  primary key (user_id, version)
);
alter table private.sync_doc_history enable row level security;   -- no policies: nobody but the owner role
revoke all on private.sync_doc_history from public, anon, authenticated;

create function private.keep_history() returns trigger
  language plpgsql security definer set search_path = '' as $$
begin
  insert into private.sync_doc_history (user_id, version, doc, saved_at)
  values (old.user_id, old.version, old.doc, old.updated_at)
  on conflict do nothing;

  delete from private.sync_doc_history h
  where h.user_id = old.user_id
    and h.version <= old.version - 20
    and (h.saved_at < now() - interval '30 days'
         or exists (select 1 from private.sync_doc_history n
                    where n.user_id = h.user_id and n.version > h.version
                      and (n.saved_at at time zone 'UTC')::date = (h.saved_at at time zone 'UTC')::date));
  return null;
end $$;
revoke all on function private.keep_history() from public, anon, authenticated;

create trigger sync_doc_history after update on public.sync_doc
  for each row when (old.doc is distinct from new.doc)
  execute function private.keep_history();
