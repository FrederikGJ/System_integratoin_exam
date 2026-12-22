-- Opretter testbrugere med forskellige saldi.
INSERT INTO soap.users (id, username, balance_ore)
VALUES
    (1, 'anna', 200000),
    (2, 'bo', 25000),
    (3, 'clara', 300000),
    (4, 'david', 100000),
    (5, 'seller', 0)
    ON CONFLICT (id) DO NOTHING;

-- Opretter åbne og afsluttede testauktioner.
INSERT INTO soap.auction_results
(id, seller_id, winner_id, winning_amount_ore, status)
VALUES
    (1, 5, NULL, NULL, 'OPEN'),
    (3, 5, 1, 75000, 'CLOSED'),
    (5, 5, 2, 60000, 'CLOSED')
    ON CONFLICT (id) DO NOTHING;

-- Opretter brugernes budhistorik.
INSERT INTO soap.bids (id, user_id, auction_id, amount_ore)
VALUES
    (1, 3, 1, 120000),
    (2, 4, 1, 145000),
    (3, 1, 3, 50000),
    (4, 2, 3, 60000),
    (5, 1, 3, 75000),
    (6, 2, 5, 60000)
    ON CONFLICT (id) DO NOTHING;

-- Sikrer, at nye bud får ledige ID'er.
SELECT setval(
               pg_get_serial_sequence('soap.bids', 'id'),
               GREATEST(
                       (SELECT MAX(id) FROM soap.bids),
                       (SELECT last_value FROM soap.bids_id_seq)
               )
       );