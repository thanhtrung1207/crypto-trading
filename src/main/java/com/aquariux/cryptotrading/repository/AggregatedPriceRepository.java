package com.aquariux.cryptotrading.repository;

import com.aquariux.cryptotrading.entity.AggregatedPrice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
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

    /**
     * Bulk-deletes price records older than the given cutoff. Used by the data
     * retention scheduler to keep the table small now that reads come from cache.
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM AggregatedPrice a WHERE a.createdAt < :cutoff")
    int deleteByCreatedAtBefore(@Param("cutoff") LocalDateTime cutoff);
}
