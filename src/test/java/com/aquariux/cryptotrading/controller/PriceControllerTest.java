package com.aquariux.cryptotrading.controller;

import com.aquariux.cryptotrading.entity.AggregatedPrice;
import com.aquariux.cryptotrading.service.PriceCacheService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PriceController.class)
class PriceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private PriceCacheService priceCacheService;

    @Test
    void getLatestPrices_Returns200() throws Exception {
        AggregatedPrice btc = AggregatedPrice.builder()
                .id(1L).tradingPair("BTCUSDT")
                .bidPrice(new BigDecimal("43000")).askPrice(new BigDecimal("43100"))
                .createdAt(LocalDateTime.now()).build();
        AggregatedPrice eth = AggregatedPrice.builder()
                .id(2L).tradingPair("ETHUSDT")
                .bidPrice(new BigDecimal("3000")).askPrice(new BigDecimal("3005"))
                .createdAt(LocalDateTime.now()).build();
        List<AggregatedPrice> prices = Arrays.asList(btc, eth);

        when(priceCacheService.getAllLatestPrices()).thenReturn(prices);

        mockMvc.perform(get("/api/v1/prices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].tradingPair").value("BTCUSDT"))
                .andExpect(jsonPath("$[0].bidPrice").value(43000))
                .andExpect(jsonPath("$[0].askPrice").value(43100))
                .andExpect(jsonPath("$[1].tradingPair").value("ETHUSDT"));
    }

    @Test
    void getLatestPrices_NoPrices_ReturnsEmptyList() throws Exception {
        when(priceCacheService.getAllLatestPrices())
                .thenReturn(Collections.emptyList());

        mockMvc.perform(get("/api/v1/prices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
