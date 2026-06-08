package com.aquariux.cryptotrading.service;

import com.aquariux.cryptotrading.dto.request.TradeRequest;
import com.aquariux.cryptotrading.dto.response.TradeResponse;
import com.aquariux.cryptotrading.entity.AggregatedPrice;
import com.aquariux.cryptotrading.entity.TradingTransaction;
import com.aquariux.cryptotrading.entity.Wallet;
import com.aquariux.cryptotrading.exception.InsufficientBalanceException;
import com.aquariux.cryptotrading.exception.PriceNotAvailableException;
import com.aquariux.cryptotrading.exception.UserNotFoundException;
import com.aquariux.cryptotrading.repository.AggregatedPriceRepository;
import com.aquariux.cryptotrading.repository.TradingTransactionRepository;
import com.aquariux.cryptotrading.repository.UserRepository;
import com.aquariux.cryptotrading.repository.WalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TradingServiceTest {

    private static final Long USER_ID = 1L;
    private static final String BTCUSDT = "BTCUSDT";

    @Mock
    private AggregatedPriceRepository aggregatedPriceRepository;
    @Mock
    private PriceCacheService priceCacheService;
    @Mock
    private WalletRepository walletRepository;
    @Mock
    private TradingTransactionRepository tradingTransactionRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private TradingService tradingService;

    private AggregatedPrice btcPrice;

    @BeforeEach
    void setUp() {
        btcPrice = AggregatedPrice.builder()
                .id(100L)
                .tradingPair(BTCUSDT)
                .bidPrice(new BigDecimal("43000"))
                .askPrice(new BigDecimal("43100"))
                .createdAt(LocalDateTime.now())
                .build();
    }

    private TradeRequest buildRequest(String type, String quantity) {
        TradeRequest request = new TradeRequest();
        request.setUserId(USER_ID);
        request.setTradingPair(BTCUSDT);
        request.setType(type);
        request.setQuantity(new BigDecimal(quantity));
        return request;
    }

    private Wallet wallet(String currency, String balance) {
        return Wallet.builder()
                .userId(USER_ID)
                .currencySymbol(currency)
                .balance(new BigDecimal(balance))
                .build();
    }

    @Test
    void executeTrade_BuySuccess() {
        TradeRequest request = buildRequest("BUY", "0.5");
        Wallet usdtWallet = wallet("USDT", "50000");
        Wallet btcWallet = wallet("BTC", "0");

        when(userRepository.existsById(USER_ID)).thenReturn(true);
        when(priceCacheService.getLatestPrice(BTCUSDT))
                .thenReturn(Optional.of(btcPrice));
        when(walletRepository.findByUserIdAndCurrencySymbolForUpdate(USER_ID, "USDT"))
                .thenReturn(Optional.of(usdtWallet));
        when(walletRepository.findByUserIdAndCurrencySymbolForUpdate(USER_ID, "BTC"))
                .thenReturn(Optional.of(btcWallet));
        when(tradingTransactionRepository.save(any(TradingTransaction.class)))
                .thenAnswer(inv -> {
                    TradingTransaction tx = inv.getArgument(0);
                    tx.setId(1L);
                    tx.setCreatedAt(LocalDateTime.now());
                    return tx;
                });

        TradeResponse response = tradingService.executeTrade(request);

        // BUY uses ask price 43100 -> total = 43100 * 0.5 = 21550
        BigDecimal expectedTotal = BigDecimal.valueOf(21550).setScale(10);
        assertThat(usdtWallet.getBalance()).isEqualByComparingTo(BigDecimal.valueOf(28450));
        assertThat(btcWallet.getBalance()).isEqualByComparingTo(BigDecimal.valueOf(0.5));
        assertThat(response.getType()).isEqualTo("BUY");
        assertThat(response.getPrice()).isEqualByComparingTo(BigDecimal.valueOf(43100));
        assertThat(response.getQuantity()).isEqualByComparingTo(BigDecimal.valueOf(0.5));
        assertThat(response.getTotalAmount()).isEqualByComparingTo(expectedTotal);

        verify(walletRepository).save(usdtWallet);
        verify(walletRepository).save(btcWallet);
        verify(tradingTransactionRepository).save(any(TradingTransaction.class));
    }

    @Test
    void executeTrade_SellSuccess() {
        TradeRequest request = buildRequest("SELL", "0.2");
        Wallet btcWallet = wallet("BTC", "1.0");
        Wallet usdtWallet = wallet("USDT", "1000");

        when(userRepository.existsById(USER_ID)).thenReturn(true);
        when(priceCacheService.getLatestPrice(BTCUSDT))
                .thenReturn(Optional.of(btcPrice));
        when(walletRepository.findByUserIdAndCurrencySymbolForUpdate(USER_ID, "BTC"))
                .thenReturn(Optional.of(btcWallet));
        when(walletRepository.findByUserIdAndCurrencySymbolForUpdate(USER_ID, "USDT"))
                .thenReturn(Optional.of(usdtWallet));
        when(tradingTransactionRepository.save(any(TradingTransaction.class)))
                .thenAnswer(inv -> {
                    TradingTransaction tx = inv.getArgument(0);
                    tx.setId(2L);
                    tx.setCreatedAt(LocalDateTime.now());
                    return tx;
                });

        TradeResponse response = tradingService.executeTrade(request);

        // SELL uses bid price 43000 -> total = 43000 * 0.2 = 8600
        assertThat(btcWallet.getBalance()).isEqualByComparingTo(BigDecimal.valueOf(0.8));
        assertThat(usdtWallet.getBalance()).isEqualByComparingTo(BigDecimal.valueOf(9600));
        assertThat(response.getType()).isEqualTo("SELL");
        assertThat(response.getPrice()).isEqualByComparingTo(BigDecimal.valueOf(43000));
        assertThat(response.getTotalAmount()).isEqualByComparingTo(BigDecimal.valueOf(8600));

        verify(walletRepository).save(btcWallet);
        verify(walletRepository).save(usdtWallet);
        verify(tradingTransactionRepository).save(any(TradingTransaction.class));
    }

    @Test
    void executeTrade_InsufficientBalance_Buy() {
        TradeRequest request = buildRequest("BUY", "1.0");
        Wallet usdtWallet = wallet("USDT", "100");
        Wallet btcWallet = wallet("BTC", "0");

        when(userRepository.existsById(USER_ID)).thenReturn(true);
        when(priceCacheService.getLatestPrice(BTCUSDT))
                .thenReturn(Optional.of(btcPrice));
        when(walletRepository.findByUserIdAndCurrencySymbolForUpdate(USER_ID, "USDT"))
                .thenReturn(Optional.of(usdtWallet));
        when(walletRepository.findByUserIdAndCurrencySymbolForUpdate(USER_ID, "BTC"))
                .thenReturn(Optional.of(btcWallet));

        assertThatThrownBy(() -> tradingService.executeTrade(request))
                .isInstanceOf(InsufficientBalanceException.class)
                .hasMessageContaining("Insufficient USDT balance");

        verify(walletRepository, never()).save(any());
        verify(tradingTransactionRepository, never()).save(any());
    }

    @Test
    void executeTrade_InsufficientBalance_Sell() {
        TradeRequest request = buildRequest("SELL", "5.0");
        Wallet btcWallet = wallet("BTC", "0.1");
        Wallet usdtWallet = wallet("USDT", "1000");

        when(userRepository.existsById(USER_ID)).thenReturn(true);
        when(priceCacheService.getLatestPrice(BTCUSDT))
                .thenReturn(Optional.of(btcPrice));
        when(walletRepository.findByUserIdAndCurrencySymbolForUpdate(USER_ID, "BTC"))
                .thenReturn(Optional.of(btcWallet));
        when(walletRepository.findByUserIdAndCurrencySymbolForUpdate(USER_ID, "USDT"))
                .thenReturn(Optional.of(usdtWallet));

        assertThatThrownBy(() -> tradingService.executeTrade(request))
                .isInstanceOf(InsufficientBalanceException.class)
                .hasMessageContaining("Insufficient BTC balance");

        verify(walletRepository, never()).save(any());
        verify(tradingTransactionRepository, never()).save(any());
    }

    @Test
    void executeTrade_PriceNotAvailable() {
        TradeRequest request = buildRequest("BUY", "0.5");

        when(userRepository.existsById(USER_ID)).thenReturn(true);
        when(priceCacheService.getLatestPrice(BTCUSDT))
                .thenReturn(Optional.empty());
        when(aggregatedPriceRepository.findTopByTradingPairOrderByCreatedAtDesc(BTCUSDT))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> tradingService.executeTrade(request))
                .isInstanceOf(PriceNotAvailableException.class)
                .hasMessageContaining("Price not available");

        verify(walletRepository, never()).save(any());
        verify(tradingTransactionRepository, never()).save(any());
    }

    @Test
    void executeTrade_UserNotFound() {
        TradeRequest request = buildRequest("BUY", "0.5");

        when(userRepository.existsById(USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> tradingService.executeTrade(request))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessageContaining("User not found");

        verify(priceCacheService, never()).getLatestPrice(any());
        verify(aggregatedPriceRepository, never()).findTopByTradingPairOrderByCreatedAtDesc(any());
        verify(walletRepository, never()).save(any());
    }

    @Test
    void getTradingHistory_Success() {
        TradingTransaction tx1 = TradingTransaction.builder()
                .id(1L).userId(USER_ID).tradingPair(BTCUSDT).transactionType("BUY")
                .price(new BigDecimal("43100")).quantity(new BigDecimal("0.5"))
                .totalAmount(new BigDecimal("21550")).createdAt(LocalDateTime.now())
                .build();
        TradingTransaction tx2 = TradingTransaction.builder()
                .id(2L).userId(USER_ID).tradingPair(BTCUSDT).transactionType("SELL")
                .price(new BigDecimal("43000")).quantity(new BigDecimal("0.2"))
                .totalAmount(new BigDecimal("8600")).createdAt(LocalDateTime.now())
                .build();

        when(userRepository.existsById(USER_ID)).thenReturn(true);
        when(tradingTransactionRepository.findByUserIdOrderByCreatedAtDesc(eq(USER_ID), any(Pageable.class)))
                .thenReturn(new PageImpl<>(Arrays.asList(tx2, tx1)));

        Page<TradeResponse> history = tradingService.getTradingHistory(USER_ID, 0, 20);

        assertThat(history.getTotalElements()).isEqualTo(2);
        List<TradeResponse> content = history.getContent();
        assertThat(content).hasSize(2);
        assertThat(content.get(0).getId()).isEqualTo(2L);
        assertThat(content.get(0).getType()).isEqualTo("SELL");
        assertThat(content.get(0).getTotalAmount()).isEqualByComparingTo(BigDecimal.valueOf(8600));
        assertThat(content.get(1).getId()).isEqualTo(1L);
        assertThat(content.get(1).getType()).isEqualTo("BUY");
    }

    @Test
    void getTradingHistory_UserNotFound() {
        when(userRepository.existsById(USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> tradingService.getTradingHistory(USER_ID, 0, 20))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessageContaining("User not found");

        verify(tradingTransactionRepository, never()).findByUserIdOrderByCreatedAtDesc(any(), any());
    }

    @Test
    void executeTrade_BuySuccess_persistsCorrectTransaction() {
        TradeRequest request = buildRequest("BUY", "0.5");
        when(userRepository.existsById(USER_ID)).thenReturn(true);
        when(priceCacheService.getLatestPrice(BTCUSDT))
                .thenReturn(Optional.of(btcPrice));
        when(walletRepository.findByUserIdAndCurrencySymbolForUpdate(eq(USER_ID), eq("USDT")))
                .thenReturn(Optional.of(wallet("USDT", "50000")));
        when(walletRepository.findByUserIdAndCurrencySymbolForUpdate(eq(USER_ID), eq("BTC")))
                .thenReturn(Optional.of(wallet("BTC", "0")));
        when(tradingTransactionRepository.save(any(TradingTransaction.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        tradingService.executeTrade(request);

        ArgumentCaptor<TradingTransaction> captor = ArgumentCaptor.forClass(TradingTransaction.class);
        verify(tradingTransactionRepository, times(1)).save(captor.capture());
        TradingTransaction saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getTradingPair()).isEqualTo(BTCUSDT);
        assertThat(saved.getTransactionType()).isEqualTo("BUY");
        assertThat(saved.getPrice()).isEqualByComparingTo(BigDecimal.valueOf(43100));
        assertThat(saved.getTotalAmount()).isEqualByComparingTo(BigDecimal.valueOf(21550));
    }
}
