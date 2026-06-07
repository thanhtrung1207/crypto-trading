package com.aquariux.cryptotrading.service;

import com.aquariux.cryptotrading.dto.request.TradeRequest;
import com.aquariux.cryptotrading.dto.response.TradeResponse;
import com.aquariux.cryptotrading.entity.AggregatedPrice;
import com.aquariux.cryptotrading.entity.TradingTransaction;
import com.aquariux.cryptotrading.entity.Wallet;
import com.aquariux.cryptotrading.enums.CurrencySymbol;
import com.aquariux.cryptotrading.enums.TradingPair;
import com.aquariux.cryptotrading.enums.TransactionType;
import com.aquariux.cryptotrading.exception.InsufficientBalanceException;
import com.aquariux.cryptotrading.exception.PriceNotAvailableException;
import com.aquariux.cryptotrading.exception.UserNotFoundException;
import com.aquariux.cryptotrading.repository.AggregatedPriceRepository;
import com.aquariux.cryptotrading.repository.TradingTransactionRepository;
import com.aquariux.cryptotrading.repository.UserRepository;
import com.aquariux.cryptotrading.repository.WalletRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class TradingService {

    private static final String USDT = CurrencySymbol.USDT.name();
    private static final int AMOUNT_SCALE = 10;

    private final AggregatedPriceRepository aggregatedPriceRepository;
    private final WalletRepository walletRepository;
    private final TradingTransactionRepository tradingTransactionRepository;
    private final UserRepository userRepository;

    public TradingService(AggregatedPriceRepository aggregatedPriceRepository,
                          WalletRepository walletRepository,
                          TradingTransactionRepository tradingTransactionRepository,
                          UserRepository userRepository) {
        this.aggregatedPriceRepository = aggregatedPriceRepository;
        this.walletRepository = walletRepository;
        this.tradingTransactionRepository = tradingTransactionRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public TradeResponse executeTrade(TradeRequest request) {
        if (!userRepository.existsById(request.getUserId())) {
            throw new UserNotFoundException("User not found: " + request.getUserId());
        }

        TradingPair tradingPair = TradingPair.valueOf(request.getTradingPair());
        TransactionType type = TransactionType.valueOf(request.getType());
        String cryptoSymbol = tradingPair.getBaseCurrency();

        AggregatedPrice latestPrice = aggregatedPriceRepository
                .findTopByTradingPairOrderByCreatedAtDesc(request.getTradingPair())
                .orElseThrow(() -> new PriceNotAvailableException(
                        "Price not available for trading pair: " + request.getTradingPair()));

        BigDecimal price = type == TransactionType.BUY
                ? latestPrice.getAskPrice()
                : latestPrice.getBidPrice();

        if (price == null) {
            throw new PriceNotAvailableException(
                    "Price not available for trading pair: " + request.getTradingPair());
        }

        BigDecimal quantity = request.getQuantity();
        BigDecimal totalAmount = price.multiply(quantity).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);

        Long userId = request.getUserId();

        if (type == TransactionType.BUY) {
            Wallet usdtWallet = getWallet(userId, USDT);
            if (usdtWallet.getBalance().compareTo(totalAmount) < 0) {
                throw new InsufficientBalanceException(
                        "Insufficient USDT balance. Required: " + totalAmount
                                + ", available: " + usdtWallet.getBalance());
            }
            usdtWallet.setBalance(usdtWallet.getBalance().subtract(totalAmount));

            Wallet cryptoWallet = getOrCreateWallet(userId, cryptoSymbol);
            cryptoWallet.setBalance(cryptoWallet.getBalance().add(quantity));

            walletRepository.save(usdtWallet);
            walletRepository.save(cryptoWallet);
        } else {
            Wallet cryptoWallet = getWallet(userId, cryptoSymbol);
            if (cryptoWallet.getBalance().compareTo(quantity) < 0) {
                throw new InsufficientBalanceException(
                        "Insufficient " + cryptoSymbol + " balance. Required: " + quantity
                                + ", available: " + cryptoWallet.getBalance());
            }
            cryptoWallet.setBalance(cryptoWallet.getBalance().subtract(quantity));

            Wallet usdtWallet = getOrCreateWallet(userId, USDT);
            usdtWallet.setBalance(usdtWallet.getBalance().add(totalAmount));

            walletRepository.save(cryptoWallet);
            walletRepository.save(usdtWallet);
        }

        TradingTransaction transaction = TradingTransaction.builder()
                .userId(userId)
                .tradingPair(request.getTradingPair())
                .transactionType(type.name())
                .price(price)
                .quantity(quantity)
                .totalAmount(totalAmount)
                .build();
        TradingTransaction saved = tradingTransactionRepository.save(transaction);

        log.info("Executed {} trade for user {} on {}: quantity={}, price={}, total={}",
                type, userId, request.getTradingPair(), quantity, price, totalAmount);

        return toResponse(saved);
    }

    public List<TradeResponse> getTradingHistory(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFoundException("User not found: " + userId);
        }
        return tradingTransactionRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    private Wallet getWallet(Long userId, String currencySymbol) {
        return walletRepository.findByUserIdAndCurrencySymbol(userId, currencySymbol)
                .orElseThrow(() -> new InsufficientBalanceException(
                        "Insufficient " + currencySymbol + " balance. No wallet found."));
    }

    private Wallet getOrCreateWallet(Long userId, String currencySymbol) {
        return walletRepository.findByUserIdAndCurrencySymbol(userId, currencySymbol)
                .orElseGet(() -> Wallet.builder()
                        .userId(userId)
                        .currencySymbol(currencySymbol)
                        .balance(BigDecimal.ZERO)
                        .build());
    }

    private TradeResponse toResponse(TradingTransaction transaction) {
        return TradeResponse.builder()
                .id(transaction.getId())
                .tradingPair(transaction.getTradingPair())
                .type(transaction.getTransactionType())
                .price(transaction.getPrice())
                .quantity(transaction.getQuantity())
                .totalAmount(transaction.getTotalAmount())
                .createdAt(transaction.getCreatedAt())
                .build();
    }
}
