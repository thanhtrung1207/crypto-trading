
-- Speeds up findTopByTradingPairOrderByCreatedAtDesc (cache miss / startup fallback).
CREATE INDEX IF NOT EXISTS idx_aggregated_prices_pair_created
ON aggregated_prices(trading_pair, created_at DESC);

-- Speeds up the data retention cleanup (delete where created_at < cutoff).
CREATE INDEX IF NOT EXISTS idx_aggregated_prices_created
ON aggregated_prices(created_at);

-- Speeds up paginated trading history lookups (findByUserIdOrderByCreatedAtDesc).
CREATE INDEX IF NOT EXISTS idx_trading_tx_user_created
ON trading_transactions(user_id, created_at DESC);
