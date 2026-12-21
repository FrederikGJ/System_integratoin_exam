-- Fast seed-data med faste id'er, så tests og Postman-beskeder altid passer.
-- Scriptet køres ved hver opstart og er idempotent: rækker, der allerede findes,
-- bliver ikke ændret, så bud afgivet siden sidste opstart bevares.
-- Tidspunkterne er relative til det øjeblik, rækkerne indsættes første gang.
-- Alle beløb er i øre.

INSERT INTO bidders (id, username) VALUES
    (1, 'anna'),
    (2, 'bo'),
    (3, 'clara'),
    (4, 'david')
ON CONFLICT (id) DO NOTHING;

-- Auktion 1 og 2 er åbne (1 har bud, 2 har ingen), auktion 3 lukkede i går, og auktion 4 starter om 7 dage.
INSERT INTO auctions (id, title, description, seller_name, starting_price, minimum_increment, current_price, highest_bidder_id, starts_at, ends_at) VALUES
    (1, 'Teaktræsskænk fra 1960''erne', 'Dansk skænk i teak med skydelåger og fire skuffer. Almindelige brugsspor.', 'Retro Møbler', 100000, 5000, 145000, 4, now() - interval '2 days', now() + interval '30 days'),
    (2, 'Racercykel med stålstel', 'Italiensk racercykel fra 1987, stelstørrelse 56 cm. Nye dæk og kabler.', 'Cykelkælderen', 250000, 10000, 250000, NULL, now() - interval '1 day', now() + interval '30 days'),
    (3, 'Signeret litografi', 'Litografi i ramme, nummereret 45 af 200 og signeret af kunstneren.', 'Galleri Nord', 50000, 2500, 75000, 1, now() - interval '8 days', now() - interval '1 day'),
    (4, 'Mekanisk armbåndsur fra 1970''erne', 'Schweizisk ur med håndoptræk og original læderrem. Går præcist.', 'Urmager Holm', 300000, 10000, 300000, NULL, now() + interval '7 days', now() + interval '14 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO bids (id, auction_id, bidder_id, amount, placed_at) VALUES
    (1, 1, 3, 120000, now() - interval '1 day'),
    (2, 1, 4, 145000, now() - interval '3 hours'),
    (3, 3, 1, 50000, now() - interval '6 days'),
    (4, 3, 2, 60000, now() - interval '4 days'),
    (5, 3, 1, 75000, now() - interval '2 days')
ON CONFLICT (id) DO NOTHING;

-- Flytter sekvenserne forbi de faste id'er, så nye rækker ikke får et id, der allerede er brugt.
SELECT setval(pg_get_serial_sequence('bidders', 'id'), (SELECT max(id) FROM bidders));
SELECT setval(pg_get_serial_sequence('auctions', 'id'), (SELECT max(id) FROM auctions));
SELECT setval(pg_get_serial_sequence('bids', 'id'), (SELECT max(id) FROM bids));
