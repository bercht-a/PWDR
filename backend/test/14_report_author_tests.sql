-- Tests für 0008: Name und Farbe des Melders, Typ Mittagessen. Läuft nach 13_approval_tests.sql.

begin;

insert into auth.users (id, email) values
    ('03000000-0000-0000-0000-000000000003', 'm1@test'),
    ('04000000-0000-0000-0000-000000000004', 'm2@test'),
    ('05000000-0000-0000-0000-000000000005', 'm3@test');

select tests.as_user('03000000-0000-0000-0000-000000000003');
insert into public.profiles (id, display_name, color) values (auth.uid(), 'Mia', '#FFB703');
select public.post_report('lunch', 46.42, 7.72, 'Burger auf der Hockenalp');

-- Ohne Profil: Meldung erscheint trotzdem, ohne Namen
select tests.as_user('05000000-0000-0000-0000-000000000005');
select public.post_report('queue', 46.42, 7.72, null);

-- Nicht befreundet und in keiner gemeinsamen Gruppe: sieht trotzdem den Namen (Entscheidung 14.12.2026)
select tests.as_user('04000000-0000-0000-0000-000000000004');
do $$ begin
    perform tests.ok((select author_name from public.list_reports(46.42, 7.72) where type = 'lunch') = 'Mia', 'Fremder sieht den Namen des Melders');
    perform tests.ok((select author_color from public.list_reports(46.42, 7.72) where type = 'lunch') = '#FFB703', 'Fremder sieht die Farbe des Melders');
    perform tests.ok((select author_name from public.list_reports(46.42, 7.72) where type = 'queue' and text is null) is null, 'Ohne Profil kein Name, Meldung sichtbar');
    perform tests.ok((select count(*) from public.profiles where id = '03000000-0000-0000-0000-000000000003') = 0, 'Profil des Melders bleibt sonst unsichtbar');
end $$;

-- Mittagessen: 2 Stunden
select tests.as_admin();
do $$ begin
    perform tests.ok((select count(*) from public.reports where type = 'lunch' and expires_at between now() + interval '119 minutes' and now() + interval '121 minutes') = 1, 'Mittagessen läuft nach 2 h ab');
end $$;

-- Anon darf die neue Funktion nicht aufrufen
select tests.as_anon();
select tests.throws($$select * from public.list_reports(46.4, 7.7)$$, 'permission denied');

rollback;

select 'ALLE MELDER-TESTS BESTANDEN' as ergebnis;
