-- Run with psql as the local database administrator against a disposable
-- Supabase database with migrations 0001 through 0018 applied. Use -v ON_ERROR_STOP=1.
-- This test simulates auth.uid(); it does not test PostgREST or client grants.
begin;

do $$
declare
  owner_id uuid := gen_random_uuid();
  building_id uuid := gen_random_uuid();
  draft_id uuid := gen_random_uuid();
  old_id uuid := gen_random_uuid();
  invalid_id uuid := gen_random_uuid();
  new_id uuid := gen_random_uuid();
  wrong_floor_id uuid := gen_random_uuid();
  old_place uuid := gen_random_uuid();
  new_place uuid := gen_random_uuid();
  old_prefix text := 'walk_' || replace(old_id::text, '-', '') || '_';
  new_prefix text := 'walk_' || replace(new_id::text, '-', '') || '_';
  before_floor jsonb;
  before_receipt jsonb;
  before_nodes jsonb;
  before_edges jsonb;
  before_places jsonb;
  archived public.route_replacement_archives%rowtype;
begin
  insert into auth.users(id) values (owner_id);
  perform set_config('request.jwt.claim.sub', owner_id::text, true);
  perform set_config('request.jwt.claims', jsonb_build_object('sub', owner_id, 'role', 'authenticated')::text, true);
  insert into public.buildings(id, building_key, name, owner_id)
    values (building_id, 'replacement_' || building_id::text, 'Replacement fixture', owner_id);
  insert into public.map_versions(id, building_id, version_no, status, created_by)
    values (draft_id, building_id, 1, 'draft', owner_id);
  insert into public.path_recordings(id, building_id, floor_key, recorder_id, status) values
    (old_id, building_id, 'main', owner_id, 'submitted'),
    (invalid_id, building_id, 'main', owner_id, 'submitted'),
    (new_id, building_id, 'main', owner_id, 'submitted'),
    (wrong_floor_id, building_id, 'other', owner_id, 'submitted');
  insert into public.path_recording_points(recording_id, seq, x, y, t_ms) values
    (old_id, 0, 0, 0, 0), (old_id, 1, 0, 1, 1000),
    (invalid_id, 0, 0, 0, 0), (invalid_id, 1, 0, 6, 1000),
    (new_id, 0, 0, 0, 0), (new_id, 1, 0, 2, 1000), (new_id, 2, 1, 2, 2000),
    (wrong_floor_id, 0, 0, 0, 0), (wrong_floor_id, 1, 0, 1, 1000);
  insert into public.path_recording_places(recording_id, place_id, sample_seq, name, category) values
    (old_id, old_place, 1, 'Old room', 'ROOM'), (new_id, new_place, 2, 'New room', 'ROOM');
  perform public.import_walking_recording_with_places(old_id, draft_id, 'Main', 0);
  insert into public.floors(version_id, floor_key, floor_number, name, width_m, height_m)
    values (draft_id, 'other', 1, 'Other', 5, 5);
  insert into public.map_nodes(version_id, node_key, floor_key, name, node_type, x, y)
    values (draft_id, 'other_fixture_node', 'other', 'Unaffected', 'JUNCTION', 1, 1);

  select to_jsonb(f) into strict before_floor from public.floors f where f.version_id = draft_id and f.floor_key = 'main';
  select to_jsonb(i) into strict before_receipt from public.walking_imports i where i.recording_id = old_id;
  select jsonb_agg(to_jsonb(n) order by n.node_key) into before_nodes from public.map_nodes n where n.version_id = draft_id and n.floor_key = 'main';
  select jsonb_agg(to_jsonb(e) order by e.edge_key) into before_edges from public.map_edges e where e.version_id = draft_id;
  select jsonb_agg(to_jsonb(p) order by p.place_id) into before_places from public.map_places p where p.version_id = draft_id;

  begin
    perform public.replace_floor_route(draft_id, old_id, wrong_floor_id, 'Main', 0, null, null, null);
    raise exception 'Expected a different-floor rejection';
  exception when raise_exception then
    if sqlerrm <> 'Both recordings must belong to this building and the same floor' then raise; end if;
  end;

  begin
    perform public.replace_floor_route(draft_id, old_id, invalid_id, 'Main', 0, null, null, null);
    raise exception 'Expected the importer to reject a discontinuous trace';
  exception when raise_exception then
    if sqlerrm <> 'Discontinuous trace' then raise; end if;
  end;

  if before_floor is distinct from (select to_jsonb(f) from public.floors f where f.version_id = draft_id and f.floor_key = 'main')
    or before_receipt is distinct from (select to_jsonb(i) from public.walking_imports i where i.recording_id = old_id)
    or before_nodes is distinct from (select jsonb_agg(to_jsonb(n) order by n.node_key) from public.map_nodes n where n.version_id = draft_id and n.floor_key = 'main')
    or before_edges is distinct from (select jsonb_agg(to_jsonb(e) order by e.edge_key) from public.map_edges e where e.version_id = draft_id)
    or before_places is distinct from (select jsonb_agg(to_jsonb(p) order by p.place_id) from public.map_places p where p.version_id = draft_id)
    or exists (select 1 from public.route_replacement_archives a where a.version_id = draft_id)
    or exists (select 1 from public.walking_imports i where i.recording_id in (invalid_id, wrong_floor_id)) then
    raise exception 'Failed replacement changed the draft, receipts, or archives';
  end if;

  perform public.replace_floor_route(draft_id, old_id, new_id, 'Main', 0, null, null, null);
  select a.* into strict archived from public.route_replacement_archives a where a.version_id = draft_id;
  if archived.floor_key is distinct from 'main' or archived.old_recording_id is distinct from old_id
    or archived.new_recording_id is distinct from new_id
    or archived.floor_snapshot is distinct from before_floor or archived.old_import_snapshot is distinct from before_receipt
    or archived.nodes is distinct from before_nodes or archived.edges is distinct from before_edges
    or archived.places is distinct from before_places then
    raise exception 'Archive does not match the pre-replacement floor';
  end if;
  if exists (select 1 from public.walking_imports i where i.recording_id = old_id)
    or not exists (select 1 from public.walking_imports i where i.recording_id = new_id and i.version_id = draft_id and i.places_imported)
    or not exists (select 1 from public.path_recordings r where r.id = old_id and r.status = 'submitted')
    or exists (select 1 from public.map_nodes n where n.version_id = draft_id and starts_with(n.node_key, old_prefix))
    or (select count(*) from public.map_nodes n where n.version_id = draft_id and n.floor_key = 'main' and starts_with(n.node_key, new_prefix)) <> 3
    or (select count(*) from public.map_edges e where e.version_id = draft_id and starts_with(e.edge_key, new_prefix)) <> 2
    or exists (select 1 from public.map_places p where p.version_id = draft_id and p.place_id = old_place)
    or not exists (select 1 from public.map_places p where p.version_id = draft_id and p.place_id = new_place and p.node_key = new_prefix || '2')
    or not exists (select 1 from public.map_nodes n where n.version_id = draft_id and n.floor_key = 'other' and n.node_key = 'other_fixture_node') then
    raise exception 'Replacement did not preserve the other floor or import the expected route and place';
  end if;
  raise notice 'PASS: different-floor rejection, rollback, and archived replacement';
end;
$$;

rollback;
