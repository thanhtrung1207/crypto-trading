package com.aquariux.cryptotrading.repository;

import com.aquariux.cryptotrading.entity.AggregatedPrice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AggregatedPriceRepository extends JpaRepository<AggregatedPrice, Long> {

    Optional<AggregatedPrice> findTopByTradingPairOrderByCreatedAtDesc(String tradingPair);

    /**
     * Returns the latest aggregated price for each distinct trading pair.
     */
    @Query("SELECT ap FROM AggregatedPrice ap WHERE ap.id IN " +
            "(SELECT MAX(inner_ap.id) FROM AggregatedPrice inner_ap GROUP BY inner_ap.tradingPair)")
    List<AggregatedPrice> findLatestPricesForAllPairs();
}
