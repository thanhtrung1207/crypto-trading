package com.aquariux.cryptotrading.controller;

import com.aquariux.cryptotrading.dto.request.TradeRequest;
import com.aquariux.cryptotrading.dto.response.TradeResponse;
import com.aquariux.cryptotrading.exception.InsufficientBalanceException;
import com.aquariux.cryptotrading.service.TradingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TradeController.class)
class TradeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private TradingService tradingService;

    private TradeRequest validRequest() {
        TradeRequest request = new TradeRequest();
        request.setUserId(1L);
        request.setTradingPair("BTCUSDT");
        request.setType("BUY");
        request.setQuantity(new BigDecimal("0.5"));
        return request;
    }

    @Test
    void executeTrade_ValidRequest_Returns201() throws Exception {
        TradeResponse response = TradeResponse.builder()
                .id(1L)
                .tradingPair("BTCUSDT")
                .type("BUY")
                .price(new BigDecimal("43100"))
                .quantity(new BigDecimal("0.5"))
                .totalAmount(new BigDecimal("21550"))
                .createdAt(LocalDateTime.now())
                .build();

        when(tradingService.executeTrade(any(TradeRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/v1/trades")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.tradingPair").value("BTCUSDT"))
                .andExpect(jsonPath("$.type").value("BUY"))
                .andExpect(jsonPath("$.price").value(43100))
                .andExpect(jsonPath("$.quantity").value(0.5))
                .andExpect(jsonPath("$.totalAmount").value(21550));
    }

    @Test
    void executeTrade_InvalidRequest_Returns400() throws Exception {
        TradeRequest invalid = new TradeRequest();
        invalid.setUserId(null);              // missing
        invalid.setTradingPair("DOGEUSDT");   // not allowed
        invalid.setType("HOLD");              // not allowed
        invalid.setQuantity(new BigDecimal("-1")); // not positive

        mockMvc.perform(post("/api/v1/trades")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void executeTrade_InsufficientBalance_Returns400() throws Exception {
        when(tradingService.executeTrade(any(TradeRequest.class)))
                .thenThrow(new InsufficientBalanceException("Insufficient USDT balance"));

        mockMvc.perform(post("/api/v1/trades")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validRequest())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_BALANCE"))
                .andExpect(jsonPath("$.message").value("Insufficient USDT balance"));
    }

    @Test
    void getTradingHistory_Returns200() throws Exception {
        TradeResponse tx = TradeResponse.builder()
                .id(1L).tradingPair("BTCUSDT").type("BUY")
                .price(new BigDecimal("43100")).quantity(new BigDecimal("0.5"))
                .totalAmount(new BigDecimal("21550")).createdAt(LocalDateTime.now())
                .build();
        Page<TradeResponse> history = new PageImpl<>(Arrays.asList(tx));

        when(tradingService.getTradingHistory(eq(1L), anyInt(), anyInt())).thenReturn(history);

        mockMvc.perform(get("/api/v1/trades").param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].type").value("BUY"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }
}
