package com.aquariux.cryptotrading.repository;

import com.aquariux.cryptotrading.entity.Wallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WalletRepository extends JpaRepository<Wallet, Long> {

    List<Wallet> findByUserId(Long userId);

    Optional<Wallet> findByUserIdAndCurrencySymbol(Long userId, String currencySymbol);

    /**
     * Reads a wallet row with a PESSIMISTIC_WRITE lock (SELECT ... FOR UPDATE).
     * Required during trade execution to prevent the TOCTOU race condition:
     * the row stays locked for the duration of the transaction so concurrent
     * trades on the same wallet are serialized and cannot both read a stale
     * balance before either commits its update.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.userId = :userId AND w.currencySymbol = :currencySymbol")
    Optional<Wallet> findByUserIdAndCurrencySymbolForUpdate(@Param("userId") Long userId,
                                                            @Param("currencySymbol") String currencySymbol);
}
