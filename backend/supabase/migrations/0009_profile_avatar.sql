-- PWDR Backend: Jedes Profil wählt eine Figur (Avatar), mit der es auf der Karte der anderen erscheint.
-- Läuft nach 0008_report_author_lunch.sql, im SQL Editor von Supabase ausführen. Das Skript ist wiederholbar.
--
-- Die Figur ist ein fester Schlüssel aus der App (app/pwdr/social/Avatar.kt), keine Bilddatei. null heisst: noch nicht
-- gewählt, die App zeigt dann die Standardfigur. Sichtbar ist sie für dieselben Personen wie Name und Farbe.

alter table public.profiles add column if not exists avatar text;

do $$
begin
    alter table public.profiles drop constraint if exists profiles_avatar_check;
    alter table public.profiles add constraint profiles_avatar_check
        check (avatar is null or avatar in ('skier', 'racer', 'boarder', 'freestyle', 'telemark', 'yeti', 'penguin', 'snowman'));
end $$;

-- Der Rückgabetyp ändert sich (Figur kommt dazu), deshalb neu anlegen.
drop function if exists public.list_friends();
create function public.list_friends()
returns table (friend_id uuid, display_name text, spoken_name text, color text, status text, avatar text)
language sql stable security definer set search_path = public, extensions, pg_temp as $$
    select p.id, p.display_name, p.spoken_name, p.color, f.status, p.avatar
    from public.friendships f
    join public.profiles p on p.id = case when f.user_a = auth.uid() then f.user_b else f.user_a end
    where auth.uid() in (f.user_a, f.user_b)
      and (f.status = 'accepted' or f.blocked_by = auth.uid());
$$;

-- Wie in 0006, mit Figur.
drop function if exists public.list_group_members(uuid);
create function public.list_group_members(p_group uuid)
returns table (member_id uuid, display_name text, spoken_name text, color text, role text,
               joined_at timestamptz, share_location boolean, visible boolean, avatar text)
language plpgsql stable security definer set search_path = public, extensions, pg_temp as $$
begin
    if auth.uid() is null then raise exception 'not_authenticated' using errcode = '28000'; end if;
    if not public.is_group_member(p_group, auth.uid()) then raise exception 'not_a_member'; end if;
    return query
        select m.user_id, coalesce(p.display_name, '?'), p.spoken_name, coalesce(p.color, '#4CC9F0'), m.role,
               m.joined_at, m.share_location,
               exists (select 1 from public.live_locations l
                       where l.user_id = m.user_id and public.can_view_location(l.user_id, l.session_id)),
               p.avatar
        from public.group_members m
        left join public.profiles p on p.id = m.user_id
        where m.group_id = p_group
        order by m.joined_at, m.user_id;
end $$;

revoke all on function public.list_friends() from public, anon;
grant execute on function public.list_friends() to authenticated;
revoke all on function public.list_group_members(uuid) from public, anon;
grant execute on function public.list_group_members(uuid) to authenticated;
