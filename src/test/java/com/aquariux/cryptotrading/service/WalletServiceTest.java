package com.aquariux.cryptotrading.service;

import com.aquariux.cryptotrading.dto.response.WalletResponse;
import com.aquariux.cryptotrading.entity.Wallet;
import com.aquariux.cryptotrading.exception.UserNotFoundException;
import com.aquariux.cryptotrading.repository.UserRepository;
import com.aquariux.cryptotrading.repository.WalletRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    private static final Long USER_ID = 1L;

    @Mock
    private WalletRepository walletRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private WalletService walletService;

    @Test
    void getWalletBalances_Success() {
        Wallet usdt = Wallet.builder().userId(USER_ID).currencySymbol("USDT")
                .balance(new BigDecimal("28450.0000000000")).build();
        Wallet btc = Wallet.builder().userId(USER_ID).currencySymbol("BTC")
                .balance(new BigDecimal("0.5000000000")).build();

        when(userRepository.existsById(USER_ID)).thenReturn(true);
        when(walletRepository.findByUserId(USER_ID)).thenReturn(Arrays.asList(usdt, btc));

        List<WalletResponse> balances = walletService.getWalletBalances(USER_ID);

        assertThat(balances).hasSize(2);
        assertThat(balances.get(0).getCurrencySymbol()).isEqualTo("USDT");
        assertThat(balances.get(0).getBalance()).isEqualByComparingTo(BigDecimal.valueOf(28450));
        assertThat(balances.get(1).getCurrencySymbol()).isEqualTo("BTC");
        assertThat(balances.get(1).getBalance()).isEqualByComparingTo(BigDecimal.valueOf(0.5));
    }

    @Test
    void getWalletBalances_UserNotFound() {
        when(userRepository.existsById(USER_ID)).thenReturn(false);

        assertThatThrownBy(() -> walletService.getWalletBalances(USER_ID))
                .isInstanceOf(UserNotFoundException.class)
                .hasMessageContaining("User not found");

        verify(walletRepository, never()).findByUserId(any());
    }
}
