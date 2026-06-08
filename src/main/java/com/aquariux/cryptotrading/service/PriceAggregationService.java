package com.aquariux.cryptotrading.service;

import com.aquariux.cryptotrading.dto.exchange.BinanceTickerResponse;
import com.aquariux.cryptotrading.dto.exchange.HuobiResponse;
import com.aquariux.cryptotrading.dto.exchange.HuobiTicker;
import com.aquariux.cryptotrading.entity.AggregatedPrice;
import com.aquariux.cryptotrading.enums.TradingPair;
import com.aquariux.cryptotrading.repository.AggregatedPriceRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Fetches ticker prices from Binance and Huobi, aggregates the best bid/ask for
 * each supported trading pair, and persists one record per pair.
 */
@Slf4j
@Service
public class PriceAggregationService {

    private static final String BINANCE_URL = "https://api.binance.com/api/v3/ticker/bookTicker";
    private static final String HUOBI_URL = "https://api.huobi.pro/market/tickers";
    private static final Duration EXCHANGE_TIMEOUT = Duration.ofSeconds(5);

    private final WebClient webClient;
    private final AggregatedPriceRepository aggregatedPriceRepository;
    private final PriceCacheService priceCacheService;

    @Autowired
    public PriceAggregationService(WebClient webClient,
                                   AggregatedPriceRepository aggregatedPriceRepository,
                                   PriceCacheService priceCacheService) {
        this.webClient = webClient;
        this.aggregatedPriceRepository = aggregatedPriceRepository;
        this.priceCacheService = priceCacheService;
    }

    /**
     * Runs a single aggregation cycle: fetch from both exchanges in parallel,
     * compute best prices and persist them. Never throws.
     */
    public void aggregatePrices() {
        Mono<List<BinanceTickerResponse>> binanceMono = fetchBinance();
        Mono<Map<String, HuobiTicker>> huobiMono = fetchHuobi();

        // Combine both calls; either may resolve to an empty result on failure.
        Map<TradingPair, List<PriceQuote>> quotesByPair =
                Mono.zip(binanceMono, huobiMono)
                        .map(tuple -> collectQuotes(tuple.getT1(), tuple.getT2()))
                        .blockOptional(EXCHANGE_TIMEOUT.plusSeconds(2))
                        .orElse(Collections.emptyMap());

        boolean anyPersisted = false;
        for (TradingPair pair : TradingPair.values()) {
            List<PriceQuote> quotes = quotesByPair.getOrDefault(pair, Collections.emptyList());
            Optional<AggregatedPrice> aggregated = aggregate(pair, quotes);
            if (aggregated.isPresent()) {
                AggregatedPrice saved = aggregatedPriceRepository.save(aggregated.get());
                // Refresh the in-memory cache so read paths see the latest price
                // without querying the (ever-growing) DB table.
                priceCacheService.updatePrice(saved);
                anyPersisted = true;
                log.info("Aggregated price saved -> pair={}, bid={}, ask={}",
                        saved.getTradingPair(), saved.getBidPrice(), saved.getAskPrice());
            } else {
                log.warn("No price data available for pair={}, skipping", pair);
            }
        }

        if (!anyPersisted) {
            log.error("Both exchanges returned no usable data; aggregation cycle skipped");
        }
    }

    /**
     * Fetches the Binance bookTicker array. Returns an empty list on any failure.
     */
    private Mono<List<BinanceTickerResponse>> fetchBinance() {
        return webClient.get()
                .uri(BINANCE_URL)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<List<BinanceTickerResponse>>() {
                })
                .timeout(EXCHANGE_TIMEOUT)
                .onErrorResume(ex -> {
                    log.warn("Failed to fetch prices from Binance: {}", ex.getMessage());
                    return Mono.just(Collections.emptyList());
                });
    }

    /**
     * Fetches the Huobi tickers and indexes them by (lowercase) symbol.
     * Returns an empty map on any failure.
     */
    private Mono<Map<String, HuobiTicker>> fetchHuobi() {
        return webClient.get()
                .uri(HUOBI_URL)
                .retrieve()
                .bodyToMono(HuobiResponse.class)
                .timeout(EXCHANGE_TIMEOUT)
                .map(this::indexHuobiTickers)
                .onErrorResume(ex -> {
                    log.warn("Failed to fetch prices from Huobi: {}", ex.getMessage());
                    return Mono.just(Collections.emptyMap());
                });
    }

    private Map<String, HuobiTicker> indexHuobiTickers(HuobiResponse response) {
        Map<String, HuobiTicker> bySymbol = new java.util.HashMap<>();
        if (response == null || response.getData() == null) {
            return bySymbol;
        }
        for (HuobiTicker ticker : response.getData()) {
            if (ticker != null && ticker.getSymbol() != null) {
                bySymbol.put(ticker.getSymbol().toLowerCase(), ticker);
            }
        }
        return bySymbol;
    }

    /**
     * Builds the list of price quotes per trading pair from both exchange payloads.
     */
    private Map<TradingPair, List<PriceQuote>> collectQuotes(List<BinanceTickerResponse> binanceTickers,
                                                             Map<String, HuobiTicker> huobiBySymbol) {
        Map<TradingPair, List<PriceQuote>> quotesByPair = new java.util.EnumMap<>(TradingPair.class);
        for (TradingPair pair : TradingPair.values()) {
            quotesByPair.put(pair, new ArrayList<>());
        }

        // Binance: symbols are upper-case (e.g. BTCUSDT)
        if (binanceTickers != null) {
            for (BinanceTickerResponse ticker : binanceTickers) {
                TradingPair pair = parsePair(ticker.getSymbol());
                if (pair == null) {
                    continue;
                }
                BigDecimal bid = parseBigDecimal(ticker.getBidPrice());
                BigDecimal ask = parseBigDecimal(ticker.getAskPrice());
                if (bid != null && ask != null) {
                    quotesByPair.get(pair).add(new PriceQuote("Binance", bid, ask));
                }
            }
        }

        // Huobi: symbols are lower-case (e.g. btcusdt)
        if (huobiBySymbol != null) {
            for (TradingPair pair : TradingPair.values()) {
                HuobiTicker ticker = huobiBySymbol.get(pair.name().toLowerCase());
                if (ticker != null && ticker.getBid() != null && ticker.getAsk() != null) {
                    quotesByPair.get(pair).add(new PriceQuote("Huobi", ticker.getBid(), ticker.getAsk()));
                }
            }
        }

        return quotesByPair;
    }

    /**
     * Aggregates the best bid (highest) and best ask (lowest) across exchanges.
     */
    private Optional<AggregatedPrice> aggregate(TradingPair pair, List<PriceQuote> quotes) {
        if (quotes == null || quotes.isEmpty()) {
            return Optional.empty();
        }

        BigDecimal bestBid = null;
        BigDecimal bestAsk = null;
        for (PriceQuote quote : quotes) {
            if (bestBid == null || quote.bid().compareTo(bestBid) > 0) {
                bestBid = quote.bid();
            }
            if (bestAsk == null || quote.ask().compareTo(bestAsk) < 0) {
                bestAsk = quote.ask();
            }
        }

        AggregatedPrice price = AggregatedPrice.builder()
                .tradingPair(pair.name())
                .bidPrice(bestBid)
                .askPrice(bestAsk)
                .build();
        return Optional.of(price);
    }

    private TradingPair parsePair(String symbol) {
        if (symbol == null) {
            return null;
        }
        for (TradingPair pair : TradingPair.values()) {
            if (pair.name().equalsIgnoreCase(symbol)) {
                return pair;
            }
        }
        return null;
    }

    private BigDecimal parseBigDecimal(String value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException ex) {
            log.warn("Unable to parse price value '{}'", value);
            return null;
        }
    }

    /**
     * Immutable holder for a single exchange's bid/ask quote for a pair.
     */
    private record PriceQuote(String exchange, BigDecimal bid, BigDecimal ask) {
    }
}
