package com.aquariux.cryptotrading.service;

import com.aquariux.cryptotrading.dto.response.WalletResponse;
import com.aquariux.cryptotrading.exception.UserNotFoundException;
import com.aquariux.cryptotrading.repository.UserRepository;
import com.aquariux.cryptotrading.repository.WalletRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class WalletService {

    private final WalletRepository walletRepository;
    private final UserRepository userRepository;

    public WalletService(WalletRepository walletRepository, UserRepository userRepository) {
        this.walletRepository = walletRepository;
        this.userRepository = userRepository;
    }

    public List<WalletResponse> getWalletBalances(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFoundException("User not found: " + userId);
        }
        return walletRepository.findByUserId(userId).stream()
                .map(wallet -> WalletResponse.builder()
                        .currencySymbol(wallet.getCurrencySymbol())
                        .balance(wallet.getBalance())
                        .build())
                .collect(Collectors.toList());
    }
}
