package com.aquariux.cryptotrading.service;

import com.aquariux.cryptotrading.entity.AggregatedPrice;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory, fast-read cache holding the latest aggregated price per trading pair.
 *
 * <p>Caching strategy:
 * <ul>
 *     <li>The {@link com.aquariux.cryptotrading.service.PriceAggregationService} writes the
 *     latest price here after persisting it to the database, so the cache always mirrors the
 *     most recent successful aggregation cycle.</li>
 *     <li>Read paths (trade execution and the price API) consult this cache first, avoiding a
 *     per-request DB query against an ever-growing table.</li>
 *     <li>The database remains the persistent store and audit trail; the cache is purely a
 *     volatile, fast-read layer rebuilt on every aggregation cycle.</li>
 * </ul>
 *
 * <p>A {@link ConcurrentHashMap} is used because writes (single scheduler thread) and reads
 * (concurrent request threads) happen in parallel; its per-entry visibility guarantees make the
 * read/write pattern here thread-safe without external synchronization.
 */
@Slf4j
@Service
public class PriceCacheService {

    // Thread-safe cache: tradingPair -> latest AggregatedPrice
    private final ConcurrentHashMap<String, AggregatedPrice> latestPrices = new ConcurrentHashMap<>();

    /**
     * Update cache with new price (called by PriceAggregationService after saving to DB).
     */
    public void updatePrice(AggregatedPrice price) {
        latestPrices.put(price.getTradingPair(), price);
        log.debug("Cache updated for {}: bid={}, ask={}",
                price.getTradingPair(), price.getBidPrice(), price.getAskPrice());
    }

    /**
     * Get latest price from cache (used by TradingService).
     */
    public Optional<AggregatedPrice> getLatestPrice(String tradingPair) {
        return Optional.ofNullable(latestPrices.get(tradingPair));
    }

    /**
     * Get all latest prices (used by PriceController).
     */
    public List<AggregatedPrice> getAllLatestPrices() {
        return new ArrayList<>(latestPrices.values());
    }

    /**
     * Check if cache has prices.
     */
    public boolean hasPrices() {
        return !latestPrices.isEmpty();
    }
}
