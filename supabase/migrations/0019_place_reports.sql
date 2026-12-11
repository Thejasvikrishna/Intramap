-- DRAFT: review before applying. Visitor reports about wrong or outdated places.
-- Visitors (including signed-out ones) submit only through submit_place_report().
-- Only people who can edit the building can read or resolve reports.

create table public.place_reports (
  id uuid primary key default gen_random_uuid(),
  building_id uuid not null references public.buildings(id) on delete cascade,
  node_key text not null check (length(node_key) between 1 and 200),
  place_name text not null check (length(place_name) between 1 and 120 and place_name !~ '[[:cntrl:]]'),
  message text not null check (length(message) between 1 and 1000),
  reporter_id uuid references auth.users(id) on delete set null,
  status text not null default 'open' check (status in ('open','resolved','dismissed')),
  created_at timestamptz not null default now(),
  resolved_at timestamptz
);

create index place_reports_building_status on public.place_reports(building_id, status, created_at desc);

alter table public.place_reports enable row level security;

revoke all on public.place_reports from anon, authenticated;
grant select on public.place_reports to authenticated;
grant update (status, resolved_at) on public.place_reports to authenticated;

create policy place_reports_read on public.place_reports for select to authenticated
  using (private.can_edit_building(building_id));
create policy place_reports_resolve on public.place_reports for update to authenticated
  using (private.can_edit_building(building_id))
  with check (private.can_edit_building(building_id));

create or replace function public.submit_place_report(
  p_building_key text,
  p_node_key text,
  p_place_name text,
  p_message text
) returns void language plpgsql security definer set search_path = '' as $$
declare
  b uuid;
  uid uuid := (select auth.uid());
  msg text := btrim(coalesce(p_message, ''));
  place text := btrim(coalesce(p_place_name, ''));
  node text := btrim(coalesce(p_node_key, ''));
begin
  select id into b from public.buildings x
  where x.building_key = p_building_key
    and exists (select 1 from public.map_versions v where v.building_id = x.id and v.status = 'published');
  if b is null then raise exception 'Unknown building'; end if;
  if length(msg) not between 1 and 1000 then raise exception 'Report must be 1 to 1000 characters'; end if;
  if length(place) not between 1 and 120 or place ~ '[[:cntrl:]]' then raise exception 'Invalid place name'; end if;
  if length(node) not between 1 and 200 then raise exception 'Invalid place reference'; end if;
  if (select count(*) from public.place_reports r where r.building_id = b and r.created_at > now() - interval '1 hour') >= 200 then
    raise exception 'Too many reports for this building. Try again later.';
  end if;
  if uid is not null and (select count(*) from public.place_reports r where r.reporter_id = uid and r.created_at > now() - interval '1 hour') >= 20 then
    raise exception 'Report limit reached. Try again later.';
  end if;
  insert into public.place_reports(building_id, node_key, place_name, message, reporter_id)
  values (b, node, place, msg, uid);
end; $$;

revoke execute on function public.submit_place_report(text, text, text, text) from public;
grant execute on function public.submit_place_report(text, text, text, text) to anon, authenticated;
