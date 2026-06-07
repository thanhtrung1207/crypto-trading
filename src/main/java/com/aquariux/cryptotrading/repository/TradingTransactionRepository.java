package com.aquariux.cryptotrading.repository;

import com.aquariux.cryptotrading.entity.TradingTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TradingTransactionRepository extends JpaRepository<TradingTransaction, Long> {

    List<TradingTransaction> findByUserIdOrderByCreatedAtDesc(Long userId);
}
