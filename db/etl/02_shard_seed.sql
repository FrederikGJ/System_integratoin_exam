BEGIN;

-- Fordeler brugerne baseret på deres ID
INSERT INTO soap.users (id, username, balance_ore)
SELECT id, username, balance_ore
FROM (
         VALUES
             (1, 'anna', 200000),
             (2, 'bo', 25000),
             (3, 'clara', 300000),
             (4, 'david', 100000),
             (5, 'seller', 0)
     ) AS seed(id, username, balance_ore)
WHERE current_database() = 'auction_shard_' || (id % 3)::text
ON CONFLICT (id) DO NOTHING;

-- Fordeler bud på samme shard som brugeren
INSERT INTO soap.bids (id, user_id, auction_id, amount_ore)
SELECT id, user_id, auction_id, amount_ore
FROM (
         VALUES
             (1, 3, 1, 120000),
             (1, 4, 1, 145000),
             (2, 1, 3, 50000),
             (3, 1, 3, 75000),
             (1, 2, 3, 60000),
             (2, 2, 5, 60000)
     ) AS seed(id, user_id, auction_id, amount_ore)
WHERE current_database() = 'auction_shard_' || (user_id % 3)::text
ON CONFLICT (id) DO NOTHING;

-- Sikrer at nye bud får ledige ID'er
SELECT setval(
               pg_get_serial_sequence('soap.bids', 'id'),
               GREATEST(
                       (SELECT COALESCE(MAX(id), 1) FROM soap.bids),
                       (SELECT last_value FROM soap.bids_id_seq)
               ),
               true
       );

COMMIT;