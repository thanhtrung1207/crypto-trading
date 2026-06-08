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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Optional;

@Slf4j
@Service
public class TradingService {

    private static final String USDT = CurrencySymbol.USDT.name();
    private static final int AMOUNT_SCALE = 10;

    private final AggregatedPriceRepository aggregatedPriceRepository;
    private final PriceCacheService priceCacheService;
    private final WalletRepository walletRepository;
    private final TradingTransactionRepository tradingTransactionRepository;
    private final UserRepository userRepository;

    public TradingService(AggregatedPriceRepository aggregatedPriceRepository,
                          PriceCacheService priceCacheService,
                          WalletRepository walletRepository,
                          TradingTransactionRepository tradingTransactionRepository,
                          UserRepository userRepository) {
        this.aggregatedPriceRepository = aggregatedPriceRepository;
        this.priceCacheService = priceCacheService;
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

        AggregatedPrice latestPrice = getLatestPrice(request.getTradingPair())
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

        // Always acquire wallet locks in a deterministic order (alphabetical by
        // currency symbol), regardless of trade direction. A BUY touches the
        // USDT and crypto wallets and so does a SELL, only in the opposite order.
        // If BUY locked USDT-then-crypto while SELL locked crypto-then-USDT, two
        // concurrent trades on the same user could each hold one lock and wait on
        // the other, producing a classic deadlock. Sorting the currencies first
        // guarantees every transaction grabs the locks in the same sequence.
        String[] currencies = new String[]{USDT, cryptoSymbol};
        Arrays.sort(currencies); // deterministic order

        Wallet firstWallet = getOrCreateWallet(userId, currencies[0]);
        Wallet secondWallet = getOrCreateWallet(userId, currencies[1]);

        // Map the locked wallets back to their logical roles.
        Wallet usdtWallet = firstWallet.getCurrencySymbol().equals(USDT) ? firstWallet : secondWallet;
        Wallet cryptoWallet = firstWallet.getCurrencySymbol().equals(USDT) ? secondWallet : firstWallet;

        if (type == TransactionType.BUY) {
            if (usdtWallet.getBalance().compareTo(totalAmount) < 0) {
                throw new InsufficientBalanceException(
                        "Insufficient USDT balance. Required: " + totalAmount
                                + ", available: " + usdtWallet.getBalance());
            }
            usdtWallet.setBalance(usdtWallet.getBalance().subtract(totalAmount));
            cryptoWallet.setBalance(cryptoWallet.getBalance().add(quantity));
        } else {
            if (cryptoWallet.getBalance().compareTo(quantity) < 0) {
                throw new InsufficientBalanceException(
                        "Insufficient " + cryptoSymbol + " balance. Required: " + quantity
                                + ", available: " + cryptoWallet.getBalance());
            }
            cryptoWallet.setBalance(cryptoWallet.getBalance().subtract(quantity));
            usdtWallet.setBalance(usdtWallet.getBalance().add(totalAmount));
        }

        walletRepository.save(usdtWallet);
        walletRepository.save(cryptoWallet);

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

    public Page<TradeResponse> getTradingHistory(Long userId, int page, int size) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFoundException("User not found: " + userId);
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return tradingTransactionRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(this::toResponse);
    }

    /**
     * Resolves the latest price for a trading pair using a fast-read strategy:
     * the in-memory cache is consulted first and, only if it has no entry yet
     * (e.g. on startup before the first aggregation cycle, or in tests that seed
     * the DB directly), it falls back to the database. This keeps the hot trade
     * path off the ever-growing prices table while staying resilient at startup.
     */
    private Optional<AggregatedPrice> getLatestPrice(String tradingPair) {
        // Try cache first
        Optional<AggregatedPrice> cached = priceCacheService.getLatestPrice(tradingPair);
        if (cached.isPresent()) {
            return cached;
        }
        // Fallback to DB (for startup before first scheduler run)
        return aggregatedPriceRepository.findTopByTradingPairOrderByCreatedAtDesc(tradingPair);
    }

    private Wallet getWallet(Long userId, String currencySymbol) {
        // Acquire a pessimistic write lock so the balance read here cannot be
        // invalidated by a concurrent trade before this transaction commits.
        return walletRepository.findByUserIdAndCurrencySymbolForUpdate(userId, currencySymbol)
                .orElseThrow(() -> new InsufficientBalanceException(
                        "Insufficient " + currencySymbol + " balance. No wallet found."));
    }

    private Wallet getOrCreateWallet(Long userId, String currencySymbol) {
        // Lock the existing row (FOR UPDATE) when present; otherwise create a new
        // wallet. Locking prevents lost updates on the credited balance.
        return walletRepository.findByUserIdAndCurrencySymbolForUpdate(userId, currencySymbol)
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
