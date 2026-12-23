-- Nulstiller udelukkende lokale SOAP-testdata
BEGIN;

-- Forhindrer nulstilling af den centrale database
DO $$
BEGIN
    IF current_database() NOT IN (
        'auction_shard_0',
        'auction_shard_1',
        'auction_shard_2'
    ) THEN
        RAISE EXCEPTION 'Reset må kun køres på shard-databaser';
END IF;
END $$;

-- Fjerner registreringen af sælgerens afregning
DELETE FROM soap.settlement_credits
WHERE auction_id = 3
  AND buyer_id = 1
  AND seller_id = 5
  AND amount_ore = 75000;

-- Fjerner betalingen fra vores Postman-test
DELETE FROM soap.payments
WHERE auction_id = 3
  AND buyer_id = 1
  AND seller_id = 5
  AND amount_ore = 75000;

-- Gendanner Annas oprindelige testsaldo
UPDATE soap.users
SET balance_ore = 200000
WHERE id = 1
  AND username = 'anna';

-- Gendanner sælgerens oprindelige testsaldo
UPDATE soap.users
SET balance_ore = 0
WHERE id = 5
  AND username = 'seller';

COMMIT;