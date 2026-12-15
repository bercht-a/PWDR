-- Tests für 0009: Figur im Profil, sichtbar in der Freundesliste und bei Gruppenmitgliedern. Läuft nach 14_report_author_tests.sql.

begin;

insert into auth.users (id, email) values
    ('06000000-0000-0000-0000-000000000006', 'av1@test'),
    ('07000000-0000-0000-0000-000000000007', 'av2@test');

-- Erlaubte Figur speichern, unbekannte abweisen
select tests.as_user('06000000-0000-0000-0000-000000000006');
insert into public.profiles (id, display_name, color, avatar) values (auth.uid(), 'Yara', '#FF5A5F', 'yeti');
select tests.throws($$update public.profiles set avatar = 'drache' where id = auth.uid()$$, 'profiles_avatar_check');
update public.profiles set avatar = 'boarder' where id = auth.uid();
create temp table t_avatar_inv as select public.create_invite() as code;
grant select on t_avatar_inv to authenticated;

-- Ohne Figur: null, die App zeigt die Standardfigur
select tests.as_user('07000000-0000-0000-0000-000000000007');
insert into public.profiles (id, display_name, color) values (auth.uid(), 'Zoe', '#2EC4B6');
select public.redeem_invite((select code from t_avatar_inv));
do $$ begin
    perform tests.ok((select avatar from public.list_friends() where display_name = 'Yara') = 'boarder', 'Freund sieht die gewählte Figur');
end $$;

select tests.as_user('06000000-0000-0000-0000-000000000006');
do $$ begin
    perform tests.ok((select avatar from public.list_friends() where display_name = 'Zoe') is null, 'Ohne Wahl ist die Figur leer');
end $$;

-- Gruppenmitglieder tragen die Figur ebenfalls
create temp table t_avatar_g as select public.create_group('Avatar-Test', 1) as id;
grant select on t_avatar_g to authenticated;
do $$ begin
    perform tests.ok((select avatar from public.list_group_members((select id from t_avatar_g))
                      where display_name = 'Yara') = 'boarder', 'Mitgliederliste zeigt die Figur');
end $$;

-- Anon darf die neu angelegten Funktionen nicht aufrufen
select tests.as_anon();
select tests.throws($$select * from public.list_friends()$$, 'permission denied');

rollback;

select 'ALLE FIGUR-TESTS BESTANDEN' as ergebnis;
