begin;
create function public.delete_unimported_walking_recording(p_recording uuid)
returns void language plpgsql security definer set search_path = '' set lock_timeout = '5s' as $$
declare r public.path_recordings%rowtype;
begin
  if auth.uid() is null then raise exception 'Sign in first' using errcode = '42501'; end if;
  select p.* into r from public.path_recordings p where p.id = p_recording for update;
  if not found or r.recorder_id is distinct from auth.uid() or private.can_edit_building(r.building_id) is not true then
    raise exception 'Recording owner and building edit permission required' using errcode = '42501';
  end if;
  if r.status is null or r.status not in ('draft','submitted')
    or exists (select 1 from public.walking_imports i where i.recording_id = p_recording)
    or exists (select 1 from public.independent_route_imports i where i.recording_id = p_recording) then
    raise exception 'Only unstaged, unimported draft or submitted recordings can be deleted';
  end if;
  delete from public.path_recordings where id = p_recording;
end;
$$;
revoke all on function public.delete_unimported_walking_recording(uuid) from public, anon, authenticated;
grant execute on function public.delete_unimported_walking_recording(uuid) to authenticated;
notify pgrst, 'reload schema';
commit;
