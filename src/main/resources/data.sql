INSERT INTO users (id, username, created_at) VALUES (1, 'default_user', CURRENT_TIMESTAMP);
INSERT INTO wallets (id, user_id, currency_symbol, balance, version, updated_at) VALUES (1, 1, 'USDT', 50000.0000000000, 0, CURRENT_TIMESTAMP);
INSERT INTO wallets (id, user_id, currency_symbol, balance, version, updated_at) VALUES (2, 1, 'BTC', 0.0000000000, 0, CURRENT_TIMESTAMP);
INSERT INTO wallets (id, user_id, currency_symbol, balance, version, updated_at) VALUES (3, 1, 'ETH', 0.0000000000, 0, CURRENT_TIMESTAMP);
