package com.aquariux.cryptotrading.controller;

import com.aquariux.cryptotrading.dto.response.WalletResponse;
import com.aquariux.cryptotrading.exception.UserNotFoundException;
import com.aquariux.cryptotrading.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WalletController.class)
class WalletControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private WalletService walletService;

    @Test
    void getWalletBalances_Returns200() throws Exception {
        List<WalletResponse> wallets = Arrays.asList(
                WalletResponse.builder().currencySymbol("USDT")
                        .balance(new BigDecimal("28450.0000000000")).build(),
                WalletResponse.builder().currencySymbol("BTC")
                        .balance(new BigDecimal("0.5000000000")).build());

        when(walletService.getWalletBalances(eq(1L))).thenReturn(wallets);

        mockMvc.perform(get("/api/v1/wallets").param("userId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].currencySymbol").value("USDT"))
                .andExpect(jsonPath("$[0].balance").value(28450.0))
                .andExpect(jsonPath("$[1].currencySymbol").value("BTC"))
                .andExpect(jsonPath("$[1].balance").value(0.5));
    }

    @Test
    void getWalletBalances_UserNotFound_Returns404() throws Exception {
        when(walletService.getWalletBalances(eq(99L)))
                .thenThrow(new UserNotFoundException("User not found: 99"));

        mockMvc.perform(get("/api/v1/wallets").param("userId", "99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("User not found: 99"));
    }
}
