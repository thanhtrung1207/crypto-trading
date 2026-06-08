package com.aquariux.cryptotrading.scheduler;

import com.aquariux.cryptotrading.repository.AggregatedPriceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Periodically prunes old aggregated price records.
 *
 * <p>Because trade execution and the price API now read from {@link
 * com.aquariux.cryptotrading.service.PriceCacheService} (in-memory), the DB no longer needs to
 * retain every historical price for fast reads. It is kept only as a short audit trail, so this
 * scheduler deletes records older than one hour to prevent unbounded table growth
 * (~17,280 rows/day at the 10s aggregation cadence).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataRetentionScheduler {

    private final AggregatedPriceRepository aggregatedPriceRepository;

    // Run every 5 minutes
    @Scheduled(fixedRate = 300000)
    public void cleanupOldPrices() {
        try {
            LocalDateTime cutoff = LocalDateTime.now().minusHours(1);
            int deletedCount = aggregatedPriceRepository.deleteByCreatedAtBefore(cutoff);
            if (deletedCount > 0) {
                log.info("Data retention: deleted {} old price records (before {})", deletedCount, cutoff);
            }
        } catch (Exception e) {
            log.error("Data retention cleanup failed", e);
        }
    }
}
