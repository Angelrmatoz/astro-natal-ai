ALTER TABLE birth_charts
    ADD COLUMN calculated BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE birth_charts
SET calculated = TRUE
WHERE datos_carta <> '{}'::jsonb;
