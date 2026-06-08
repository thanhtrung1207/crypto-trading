package com.aquariux.cryptotrading.integration;

import com.aquariux.cryptotrading.dto.request.TradeRequest;
import com.aquariux.cryptotrading.dto.response.TradeResponse;
import com.aquariux.cryptotrading.dto.response.WalletResponse;
import com.aquariux.cryptotrading.entity.AggregatedPrice;
import com.aquariux.cryptotrading.repository.AggregatedPriceRepository;
import com.aquariux.cryptotrading.scheduler.PriceAggregationScheduler;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.type.CollectionType;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end test covering price seeding, BUY/SELL trades and wallet/history changes.
 * Relies on data.sql which seeds user 1 with 50000 USDT, 0 BTC and 0 ETH.
 * The scheduler is mocked so it never fetches real exchange prices during the test.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CryptoTradingIntegrationTest {

    private static final Long USER_ID = 1L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AggregatedPriceRepository aggregatedPriceRepository;

    // Prevent the real scheduled aggregation (and outbound HTTP calls) from running.
    @MockBean
    private PriceAggregationScheduler priceAggregationScheduler;

    @Test
    void fullTradingFlow_BuyThenSell() throws Exception {
        // 1. Seed a BTCUSDT price: bid 43000, ask 43100
        aggregatedPriceRepository.save(AggregatedPrice.builder()
                .tradingPair("BTCUSDT")
                .bidPrice(new BigDecimal("43000"))
                .askPrice(new BigDecimal("43100"))
                .build());

        // 2. BUY 0.5 BTC -> uses ask price 43100 -> cost = 21550 USDT
        TradeResponse buy = executeTrade("BUY", "0.5");
        assertThat(buy.getType()).isEqualTo("BUY");
        assertThat(buy.getPrice()).isEqualByComparingTo(BigDecimal.valueOf(43100));
        assertThat(buy.getTotalAmount()).isEqualByComparingTo(BigDecimal.valueOf(21550));

        // 3. Verify wallets: USDT 50000 - 21550 = 28450 ; BTC 0 + 0.5 = 0.5
        Map<String, BigDecimal> afterBuy = walletBalances();
        assertThat(afterBuy.get("USDT")).isEqualByComparingTo(BigDecimal.valueOf(28450));
        assertThat(afterBuy.get("BTC")).isEqualByComparingTo(BigDecimal.valueOf(0.5));

        // 4. Verify history contains the BUY transaction
        List<TradeResponse> historyAfterBuy = tradingHistory();
        assertThat(historyAfterBuy).hasSize(1);
        assertThat(historyAfterBuy.get(0).getType()).isEqualTo("BUY");

        // 5. SELL 0.2 BTC -> uses bid price 43000 -> proceeds = 8600 USDT
        TradeResponse sell = executeTrade("SELL", "0.2");
        assertThat(sell.getType()).isEqualTo("SELL");
        assertThat(sell.getPrice()).isEqualByComparingTo(BigDecimal.valueOf(43000));
        assertThat(sell.getTotalAmount()).isEqualByComparingTo(BigDecimal.valueOf(8600));

        // 6. Verify wallets: BTC 0.5 - 0.2 = 0.3 ; USDT 28450 + 8600 = 37050
        Map<String, BigDecimal> afterSell = walletBalances();
        assertThat(afterSell.get("BTC")).isEqualByComparingTo(BigDecimal.valueOf(0.3));
        assertThat(afterSell.get("USDT")).isEqualByComparingTo(BigDecimal.valueOf(37050));

        // History now has both transactions
        assertThat(tradingHistory()).hasSize(2);
    }

    private TradeResponse executeTrade(String type, String quantity) throws Exception {
        TradeRequest request = new TradeRequest();
        request.setUserId(USER_ID);
        request.setTradingPair("BTCUSDT");
        request.setType(type);
        request.setQuantity(new BigDecimal(quantity));

        MvcResult result = mockMvc.perform(post("/api/v1/trades")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readValue(result.getResponse().getContentAsString(), TradeResponse.class);
    }

    private Map<String, BigDecimal> walletBalances() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/wallets").param("userId", String.valueOf(USER_ID)))
                .andExpect(status().isOk())
                .andReturn();

        CollectionType type = objectMapper.getTypeFactory()
                .constructCollectionType(List.class, WalletResponse.class);
        List<WalletResponse> wallets = objectMapper.readValue(result.getResponse().getContentAsString(), type);
        return wallets.stream()
                .collect(Collectors.toMap(WalletResponse::getCurrencySymbol, WalletResponse::getBalance));
    }

    private List<TradeResponse> tradingHistory() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/trades").param("userId", String.valueOf(USER_ID)))
                .andExpect(status().isOk())
                .andReturn();

        // GET /api/v1/trades now returns a Spring Data Page (JSON object with a
        // "content" array), so read the content node and deserialize that.
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode content = root.get("content");
        CollectionType type = objectMapper.getTypeFactory()
                .constructCollectionType(List.class, TradeResponse.class);
        return objectMapper.readValue(content.traverse(objectMapper), type);
    }
}
