package com.aquariux.cryptotrading.service;

import com.aquariux.cryptotrading.dto.exchange.BinanceTickerResponse;
import com.aquariux.cryptotrading.dto.exchange.HuobiResponse;
import com.aquariux.cryptotrading.dto.exchange.HuobiTicker;
import com.aquariux.cryptotrading.entity.AggregatedPrice;
import com.aquariux.cryptotrading.repository.AggregatedPriceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PriceAggregationServiceTest {

    private static final String BINANCE_URL = "https://api.binance.com/api/v3/ticker/bookTicker";
    private static final String HUOBI_URL = "https://api.huobi.pro/market/tickers";

    @Mock
    private WebClient webClient;
    @Mock
    private AggregatedPriceRepository aggregatedPriceRepository;
    @Mock
    private PriceCacheService priceCacheService;

    @InjectMocks
    private PriceAggregationService priceAggregationService;

    @Mock
    @SuppressWarnings("rawtypes")
    private WebClient.RequestHeadersUriSpec uriSpec;
    @Mock
    @SuppressWarnings("rawtypes")
    private WebClient.RequestHeadersSpec binanceHeadersSpec;
    @Mock
    @SuppressWarnings("rawtypes")
    private WebClient.RequestHeadersSpec huobiHeadersSpec;
    @Mock
    private WebClient.ResponseSpec binanceResponseSpec;
    @Mock
    private WebClient.ResponseSpec huobiResponseSpec;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(webClient.get()).thenReturn(uriSpec);
        when(uriSpec.uri(BINANCE_URL)).thenReturn(binanceHeadersSpec);
        when(uriSpec.uri(HUOBI_URL)).thenReturn(huobiHeadersSpec);
        when(binanceHeadersSpec.retrieve()).thenReturn(binanceResponseSpec);
        when(huobiHeadersSpec.retrieve()).thenReturn(huobiResponseSpec);
    }

    private BinanceTickerResponse binanceTicker(String symbol, String bid, String ask) {
        BinanceTickerResponse ticker = new BinanceTickerResponse();
        ticker.setSymbol(symbol);
        ticker.setBidPrice(bid);
        ticker.setAskPrice(ask);
        return ticker;
    }

    private HuobiTicker huobiTicker(String symbol, String bid, String ask) {
        HuobiTicker ticker = new HuobiTicker();
        ticker.setSymbol(symbol);
        ticker.setBid(new BigDecimal(bid));
        ticker.setAsk(new BigDecimal(ask));
        return ticker;
    }

    @SuppressWarnings("unchecked")
    private void stubBinance(Mono<List<BinanceTickerResponse>> mono) {
        when(binanceResponseSpec.bodyToMono(any(ParameterizedTypeReference.class))).thenReturn((Mono) mono);
    }

    private void stubHuobi(Mono<HuobiResponse> mono) {
        when(huobiResponseSpec.bodyToMono(eq(HuobiResponse.class))).thenReturn(mono);
    }

    @Test
    void aggregatePrices_BothExchangesSuccess() {
        // Binance BTC: bid 43000 / ask 43100 ; Huobi BTC: bid 43050 / ask 43090
        stubBinance(Mono.just(List.of(binanceTicker("BTCUSDT", "43000", "43100"))));

        HuobiResponse huobiResponse = new HuobiResponse();
        huobiResponse.setStatus("ok");
        huobiResponse.setData(List.of(huobiTicker("btcusdt", "43050", "43090")));
        stubHuobi(Mono.just(huobiResponse));

        when(aggregatedPriceRepository.save(any(AggregatedPrice.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        priceAggregationService.aggregatePrices();

        ArgumentCaptor<AggregatedPrice> captor = ArgumentCaptor.forClass(AggregatedPrice.class);
        verify(aggregatedPriceRepository).save(captor.capture());
        AggregatedPrice saved = captor.getValue();
        assertThat(saved.getTradingPair()).isEqualTo("BTCUSDT");
        // best bid = highest = 43050 (Huobi), best ask = lowest = 43090 (Huobi)
        assertThat(saved.getBidPrice()).isEqualByComparingTo(BigDecimal.valueOf(43050));
        assertThat(saved.getAskPrice()).isEqualByComparingTo(BigDecimal.valueOf(43090));
        // The cache must be refreshed with the persisted price.
        verify(priceCacheService).updatePrice(saved);
    }

    @Test
    void aggregatePrices_OneExchangeFails() {
        // Binance fails, only Huobi data is used
        stubBinance(Mono.error(new RuntimeException("Binance down")));

        HuobiResponse huobiResponse = new HuobiResponse();
        huobiResponse.setStatus("ok");
        huobiResponse.setData(List.of(huobiTicker("btcusdt", "42000", "42100")));
        stubHuobi(Mono.just(huobiResponse));

        when(aggregatedPriceRepository.save(any(AggregatedPrice.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        priceAggregationService.aggregatePrices();

        ArgumentCaptor<AggregatedPrice> captor = ArgumentCaptor.forClass(AggregatedPrice.class);
        verify(aggregatedPriceRepository).save(captor.capture());
        AggregatedPrice saved = captor.getValue();
        assertThat(saved.getTradingPair()).isEqualTo("BTCUSDT");
        assertThat(saved.getBidPrice()).isEqualByComparingTo(BigDecimal.valueOf(42000));
        assertThat(saved.getAskPrice()).isEqualByComparingTo(BigDecimal.valueOf(42100));
        verify(priceCacheService).updatePrice(saved);
    }

    @Test
    void aggregatePrices_BothExchangesFail() {
        stubBinance(Mono.error(new RuntimeException("Binance down")));
        stubHuobi(Mono.error(new RuntimeException("Huobi down")));

        priceAggregationService.aggregatePrices();

        verify(aggregatedPriceRepository, never()).save(any());
        verify(priceCacheService, never()).updatePrice(any());
    }

    @Test
    void aggregatePrices_EmptyResponses_NothingSaved() {
        stubBinance(Mono.just(Collections.emptyList()));
        HuobiResponse huobiResponse = new HuobiResponse();
        huobiResponse.setStatus("ok");
        huobiResponse.setData(Collections.emptyList());
        stubHuobi(Mono.just(huobiResponse));

        priceAggregationService.aggregatePrices();

        verify(aggregatedPriceRepository, never()).save(any());
        verify(priceCacheService, never()).updatePrice(any());
    }
}
