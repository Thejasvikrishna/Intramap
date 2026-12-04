begin;

create table if not exists public.route_replacement_archives (
  id uuid primary key default gen_random_uuid(),
  created_at timestamptz not null default now(),
  version_id uuid not null,
  floor_key text not null,
  old_recording_id uuid not null,
  new_recording_id uuid not null,
  nodes jsonb not null,
  edges jsonb not null,
  places jsonb not null
);
alter table public.route_replacement_archives
  add column if not exists floor_snapshot jsonb,
  add column if not exists old_import_snapshot jsonb;
alter table public.route_replacement_archives enable row level security;
revoke all on table public.route_replacement_archives from public, anon, authenticated;

create or replace function public.replace_floor_route(
  p_draft uuid, p_old_recording uuid, p_new_recording uuid,
  p_floor_name text, p_floor_number integer,
  p_start_node text, p_facing_node text, p_end_node text
) returns void language plpgsql security definer
set search_path = '' set lock_timeout = '5s' as $$
declare
  v public.map_versions%rowtype;
  old_rec public.path_recordings%rowtype;
  new_rec public.path_recordings%rowtype;
  receipt public.walking_imports%rowtype;
  target public.floors%rowtype;
  prefix text;
  old_keys text[];
  archived_nodes jsonb;
  archived_edges jsonb;
  archived_places jsonb;
begin
  if auth.uid() is null then raise exception 'Sign in first' using errcode = '42501'; end if;
  if p_old_recording is null or p_new_recording is null or p_old_recording = p_new_recording then
    raise exception 'Select two distinct recordings';
  end if;
  if p_start_node is not null or p_facing_node is not null or p_end_node is not null then
    raise exception 'Replacement cannot use landmarks from the old route';
  end if;

  select * into v from public.map_versions where id = p_draft for update;
  if not found or v.status is distinct from 'draft' or private.can_edit_building(v.building_id) is not true then
    raise exception 'Draft edit permission required' using errcode = '42501';
  end if;
  perform r.id from public.path_recordings r
    where r.id in (p_old_recording, p_new_recording) order by r.id for update;
  select * into old_rec from public.path_recordings where id = p_old_recording;
  select * into new_rec from public.path_recordings where id = p_new_recording;
  if old_rec.building_id is distinct from v.building_id
     or new_rec.building_id is distinct from v.building_id
     or new_rec.floor_key is distinct from old_rec.floor_key then
    raise exception 'Both recordings must belong to this building and the same floor';
  end if;
  if new_rec.status is distinct from 'submitted'
     or new_rec.start_anchor_key is not null or new_rec.end_anchor_key is not null then
    raise exception 'Replacement requires an unanchored submitted recording';
  end if;

  lock table public.floors, public.map_nodes, public.map_edges, public.reference_anchors,
    public.map_places, public.reference_images in share row exclusive mode;
  select * into receipt from public.walking_imports where recording_id = p_old_recording for update;
  if not found or receipt.version_id is distinct from p_draft then
    raise exception 'The old recording is no longer imported into this draft';
  end if;
  if exists (select 1 from public.walking_imports i where i.recording_id = p_new_recording)
     or exists (select 1 from public.independent_route_imports i where i.recording_id = p_new_recording) then
    raise exception 'Replacement recording must not already be imported or staged';
  end if;
  if exists (select 1 from public.walking_imports i join public.path_recordings r on r.id = i.recording_id
    where i.version_id = p_draft and r.floor_key = old_rec.floor_key and r.id <> p_old_recording) then
    raise exception 'Cannot replace a floor with multiple imported recordings';
  end if;

  select * into target from public.floors f where f.version_id = p_draft and f.floor_key = old_rec.floor_key;
  if not found then raise exception 'Draft floor not found'; end if;
  if target.name is distinct from btrim(p_floor_name) or target.floor_number is distinct from p_floor_number then
    raise exception 'Floor metadata changed; reload the saved floor before replacing';
  end if;
  if target.plan_path is not null
    or exists (select 1 from public.reference_anchors a where a.version_id = p_draft and a.floor_key = target.floor_key)
    or exists (select 1 from public.reference_images i where i.version_id = p_draft and i.floor_id = target.floor_key) then
    raise exception 'Cannot replace a floor with a plan or registered references';
  end if;

  prefix := 'walk_' || replace(p_old_recording::text, '-', '') || '_';
  select array_agg(n.node_key), jsonb_agg(to_jsonb(n) order by n.node_key)
    into old_keys, archived_nodes
    from public.map_nodes n where n.version_id = p_draft and n.floor_key = target.floor_key;
  if old_keys is null or exists (select 1 from public.map_nodes n
    where n.version_id = p_draft and n.floor_key = target.floor_key
      and (not starts_with(n.node_key, prefix) or n.connector_group_id is not null)) then
    raise exception 'Floor must contain only nodes from the old recording and no connector landings';
  end if;
  if exists (select 1 from public.map_edges e
    where e.version_id = p_draft and (e.from_key = any(old_keys) or e.to_key = any(old_keys))
      and (not (e.from_key = any(old_keys) and e.to_key = any(old_keys)) or not starts_with(e.edge_key, prefix))) then
    raise exception 'Cannot replace a floor with cross-floor links or separately created edges';
  end if;

  select coalesce(jsonb_agg(to_jsonb(e) order by e.edge_key), '[]'::jsonb) into archived_edges
    from public.map_edges e where e.version_id = p_draft and e.from_key = any(old_keys) and e.to_key = any(old_keys);
  select coalesce(jsonb_agg(to_jsonb(p) order by p.place_id), '[]'::jsonb) into archived_places
    from public.map_places p where p.version_id = p_draft and p.node_key = any(old_keys);
  insert into public.route_replacement_archives
    (version_id, floor_key, old_recording_id, new_recording_id, nodes, edges, places, floor_snapshot, old_import_snapshot)
    values (p_draft, target.floor_key, p_old_recording, p_new_recording,
      archived_nodes, archived_edges, archived_places, to_jsonb(target), to_jsonb(receipt));

  delete from public.map_places p where p.version_id = p_draft and p.node_key = any(old_keys);
  delete from public.map_edges e where e.version_id = p_draft and e.from_key = any(old_keys) and e.to_key = any(old_keys);
  delete from public.map_nodes n where n.version_id = p_draft and n.floor_key = target.floor_key and n.node_key = any(old_keys);
  delete from public.walking_imports i where i.version_id = p_draft and i.recording_id = p_old_recording;

  perform public.import_walking_recording_with_places(
    p_new_recording, p_draft, target.name, target.floor_number, null, null, null);
end;
$$;

revoke all on function public.replace_floor_route(uuid,uuid,uuid,text,integer,text,text,text) from public, anon, authenticated;
grant execute on function public.replace_floor_route(uuid,uuid,uuid,text,integer,text,text,text) to authenticated;
notify pgrst, 'reload schema';
commit;
