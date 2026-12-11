-- DRAFT: review before applying. Not applied to any database.
--
-- Why: buildings_insert currently lets any signed-in user create a building they own.
-- Today only accounts you create can sign in, so this is harmless. If visitors can ever sign up,
-- every visitor could create buildings and use the Studio workflow on them.
-- Path recordings are already limited by private.can_edit_building(), so they are not affected.
--
-- This adds an allowlist of people who may create buildings. Existing owners and members are
-- added automatically so no current editor loses access.

create table if not exists public.approved_editors (
  user_id uuid primary key references auth.users(id) on delete cascade,
  added_at timestamptz not null default now()
);

alter table public.approved_editors enable row level security;
revoke all on public.approved_editors from anon, authenticated;
grant select on public.approved_editors to authenticated;

create policy approved_editors_self_read on public.approved_editors for select to authenticated
  using (user_id = (select auth.uid()));

insert into public.approved_editors(user_id)
select distinct owner_id from public.buildings
union
select distinct user_id from public.building_members
on conflict do nothing;

create or replace function private.is_approved_editor()
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.approved_editors e where e.user_id = (select auth.uid()));
$$;
grant execute on function private.is_approved_editor() to authenticated;

drop policy if exists buildings_insert on public.buildings;
create policy buildings_insert on public.buildings for insert to authenticated
  with check (owner_id = (select auth.uid()) and private.is_approved_editor());

-- To approve a new editor after this migration, run as the project owner:
--   insert into public.approved_editors(user_id) values ('<auth user uuid>');
