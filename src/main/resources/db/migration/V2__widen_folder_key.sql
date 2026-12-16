-- Locale.ROOT can expand a single letter to a base letter and a combining mark.
ALTER TABLE folders ALTER COLUMN name_key SET DATA TYPE VARCHAR(96);
