-- Fast seed-data med faste id'er, så tests og Postman-requests altid passer.
-- Scriptet køres ved hver opstart og er idempotent: rækker, der allerede findes,
-- bliver ikke ændret, så anmeldelser og watchlists oprettet siden sidste opstart bevares.
-- Tidspunkterne er relative til det øjeblik, rækkerne indsættes første gang.
-- Alle beløb er i øre.

INSERT INTO sellers (id, name, description) VALUES
    (1, 'Retro Møbler', 'Danske designmøbler fra 1950''erne til 1970''erne, istandsat på eget værksted.'),
    (2, 'Cykelkælderen', 'Brugte racercykler og reservedele til klassiske stålstel.'),
    (3, 'Galleri Nord', 'Litografier, plakater og mindre malerier af nordiske kunstnere.'),
    (4, 'Urmager Holm', 'Mekaniske armbåndsure, efterset og med et års garanti.')
ON CONFLICT (id) DO NOTHING;

INSERT INTO auctions (id, seller_id, title, starting_price, ends_at) VALUES
    (1, 1, 'Teaktræsskænk fra 1960''erne', 100000, now() + interval '30 days'),
    (2, 2, 'Racercykel med stålstel', 250000, now() + interval '30 days'),
    (3, 3, 'Signeret litografi', 50000, now() + interval '14 days'),
    (4, 4, 'Mekanisk armbåndsur fra 1970''erne', 300000, now() + interval '21 days')
ON CONFLICT (id) DO NOTHING;

-- Passwords er hashet med bcrypt (cost 10) på forhånd. De står i README.md og gælder kun lokal udvikling.
-- anna følger auktion 2, og bo følger auktion 1 og 3. Watchlist-rækkerne indsættes i samme sætning som
-- brugerne og kun for brugere, der bliver oprettet nu. Ellers ville en auktion, som en bruger har fjernet
-- fra sin watchlist, komme tilbage ved næste opstart.
WITH new_users AS (
    INSERT INTO users (id, username, password_hash) VALUES
        (1, 'anna', '$2a$10$wdEShBfcQosJLx3ajjJz8uZQ.7oS9p/0RNUMr6qxpKgfztoxpJk4e'),
        (2, 'bo', '$2a$10$QNxOMnpbBDgVaQ4px18qjelJ2GSHuDQb7fE6RnHaK1Z/Him767A2m'),
        (3, 'clara', '$2a$10$b2Drawkr7HVZPnhJ1AUp0ekEpVEgBb8/95Ee3j4JwlmUeaNwdF8tO'),
        (4, 'david', '$2a$10$81s/rDssUsHg7vLlAzpWlOPS7Z2JgWnjx1QDwY7kp1sQ7M47q5xJK')
    ON CONFLICT (id) DO NOTHING
    RETURNING id
)
INSERT INTO watchlist_entries (user_id, auction_id, added_at)
SELECT seed_entries.user_id, seed_entries.auction_id, seed_entries.added_at
  FROM (VALUES
        (1, 2, now() - interval '2 days'),
        (2, 1, now() - interval '5 days'),
        (2, 3, now() - interval '1 day')
       ) AS seed_entries (user_id, auction_id, added_at)
  JOIN new_users ON new_users.id = seed_entries.user_id;

-- Sælger 1 har to anmeldelser (gennemsnit 4,5), sælger 2 og 3 har én hver, og sælger 4 har ingen.
INSERT INTO seller_reviews (id, seller_id, author_id, rating, comment, created_at) VALUES
    (1, 1, 2, 5, 'Skænken var præcis som beskrevet, og den blev leveret til tiden.', now() - interval '6 days'),
    (2, 1, 3, 4, 'Flot stand og god kommunikation, men fragten var dyr.', now() - interval '4 days'),
    (3, 2, 1, 3, 'Cyklen var fin, men der gik over en uge, før den blev sendt.', now() - interval '3 days'),
    (4, 3, 4, 5, 'Litografiet var pakket omhyggeligt ind og kom hurtigt frem.', now() - interval '1 day')
ON CONFLICT (id) DO NOTHING;

-- Flytter sekvenserne forbi de faste id'er, så nye rækker ikke får et id, der allerede er brugt.
SELECT setval(pg_get_serial_sequence('users', 'id'), (SELECT max(id) FROM users));
SELECT setval(pg_get_serial_sequence('sellers', 'id'), (SELECT max(id) FROM sellers));
SELECT setval(pg_get_serial_sequence('auctions', 'id'), (SELECT max(id) FROM auctions));
SELECT setval(pg_get_serial_sequence('seller_reviews', 'id'), (SELECT max(id) FROM seller_reviews));
