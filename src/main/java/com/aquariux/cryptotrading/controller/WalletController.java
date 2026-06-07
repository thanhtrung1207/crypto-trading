package com.aquariux.cryptotrading.controller;

import com.aquariux.cryptotrading.dto.response.WalletResponse;
import com.aquariux.cryptotrading.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/wallets")
@Tag(name = "Wallet", description = "Wallet APIs")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping
    @Operation(summary = "Get wallet balances",
            description = "Returns all wallet balances for the given user")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Wallet balances retrieved successfully"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    public List<WalletResponse> getWalletBalances(@RequestParam Long userId) {
        return walletService.getWalletBalances(userId);
    }
}
