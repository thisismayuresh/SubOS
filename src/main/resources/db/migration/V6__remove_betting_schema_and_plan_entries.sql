DROP TABLE IF EXISTS bets;
DROP TABLE IF EXISTS bet_selections;
DROP TABLE IF EXISTS bet_markets;
DROP TABLE IF EXISTS bet_events;

ALTER TABLE plans DROP COLUMN IF EXISTS entries_per_purchase;

DELETE FROM app_settings WHERE setting_key LIKE 'betting.%';
