-- PWDR Backend: Meldungen zeigen den Melder (Anzeigename und Farbe), neuer Typ "Mittagessen" (lunch).
-- Läuft nach 0007_approval.sql, im SQL Editor von Supabase ausführen. Das Skript ist wiederholbar.
--
-- Entscheidung 14.12.2026: Der Name des Melders ist für alle angemeldeten Nutzer sichtbar. Neue Konten werden vom
-- Admin freigegeben (0007), die App nutzen also nur bekannte Personen.

-- Typ-Prüfung um 'lunch' erweitern (wie in 0005, der Name der alten Prüfung kann vom System vergeben sein).
do $$
declare c record;
begin
    for c in
        select conname from pg_constraint
        where conrelid = 'public.reports'::regclass and contype = 'c' and pg_get_constraintdef(oid) like '%queue%'
    loop
        execute format('alter table public.reports drop constraint %I', c.conname);
    end loop;
    alter table public.reports add constraint reports_type_check
        check (type in ('queue', 'snow', 'piste', 'warning', 'apres', 'lunch', 'other'));
end $$;

-- Wie in 0005, mit Mittagessen (2 Stunden).
create or replace function public.post_report(p_type text, p_lat double precision, p_lon double precision, p_text text)
returns uuid
language plpgsql security definer set search_path = public, extensions, pg_temp as $$
declare
    uid uuid := auth.uid();
    hours int;
    clean text := nullif(btrim(coalesce(p_text, '')), '');
    rid uuid;
begin
    if uid is null then raise exception 'not_authenticated' using errcode = '28000'; end if;
    hours := case p_type
        when 'queue' then 2 when 'piste' then 4 when 'warning' then 4 when 'snow' then 6
        when 'apres' then 6 when 'lunch' then 2 when 'other' then 2 end;
    if hours is null then raise exception 'invalid_type'; end if;
    if p_lat not between -90 and 90 or p_lon not between -180 and 180 then raise exception 'invalid_position'; end if;
    if clean is not null and char_length(clean) > 140 then raise exception 'text_too_long'; end if;
    if (select count(*) from public.reports where user_id = uid and created_at > now() - interval '1 hour') >= 10 then
        raise exception 'too_many_reports';
    end if;

    insert into public.reports (user_id, type, geom, lat, lon, text, expires_at)
    values (uid, p_type, st_setsrid(st_makepoint(p_lon, p_lat), 4326)::geography, p_lat, p_lon, clean,
            now() + make_interval(hours => hours))
    returning id into rid;
    return rid;
end $$;

-- Der Rückgabetyp ändert sich (Name und Farbe des Melders), deshalb neu anlegen.
drop function if exists public.list_reports(double precision, double precision, integer);
create function public.list_reports(p_lat double precision, p_lon double precision, p_radius_m integer default 30000)
returns table (
    id uuid, type text, lat double precision, lon double precision, text text,
    created_at timestamptz, expires_at timestamptz,
    up_votes integer, down_votes integer, my_vote integer, mine boolean,
    author_name text, author_color text
)
language plpgsql stable security definer set search_path = public, extensions, pg_temp as $$
declare uid uuid := auth.uid();
begin
    if uid is null then raise exception 'not_authenticated' using errcode = '28000'; end if;
    return query
    select r.id, r.type, r.lat, r.lon, r.text, r.created_at, r.expires_at,
           coalesce(v.up, 0)::integer, coalesce(v.down, 0)::integer,
           coalesce(mv.vote, 0)::integer, (r.user_id = uid),
           p.display_name, p.color
    from public.reports r
    left join public.profiles p on p.id = r.user_id
    left join lateral (
        select count(*) filter (where vote = 1) as up, count(*) filter (where vote = -1) as down
        from public.report_votes where report_id = r.id
    ) v on true
    left join public.report_votes mv on mv.report_id = r.id and mv.user_id = uid
    where r.expires_at > now()
      and st_dwithin(r.geom, st_setsrid(st_makepoint(p_lon, p_lat), 4326)::geography, least(greatest(p_radius_m, 100), 100000))
      and not (coalesce(v.down, 0) >= 3 and coalesce(v.down, 0) > coalesce(v.up, 0))
    order by r.created_at desc
    limit 200;
end $$;

revoke all on function public.post_report(text, double precision, double precision, text) from public, anon;
grant execute on function public.post_report(text, double precision, double precision, text) to authenticated;
revoke all on function public.list_reports(double precision, double precision, integer) from public, anon;
grant execute on function public.list_reports(double precision, double precision, integer) to authenticated;
