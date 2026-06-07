package com.aquariux.cryptotrading.scheduler;

import com.aquariux.cryptotrading.service.PriceAggregationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Triggers price aggregation from configured exchanges on a fixed interval.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PriceAggregationScheduler {

    private final PriceAggregationService priceAggregationService;

    /**
     * Runs every 10 seconds. Any exception is swallowed so the scheduler keeps running.
     */
    @Scheduled(fixedRate = 10000)
    public void aggregatePrices() {
        log.info("Starting price aggregation cycle");
        try {
            priceAggregationService.aggregatePrices();
            log.info("Completed price aggregation cycle");
        } catch (Exception ex) {
            log.error("Price aggregation cycle failed: {}", ex.getMessage(), ex);
        }
    }
}
