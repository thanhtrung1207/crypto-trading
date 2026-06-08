package com.aquariux.cryptotrading.controller;

import com.aquariux.cryptotrading.dto.request.TradeRequest;
import com.aquariux.cryptotrading.dto.response.TradeResponse;
import com.aquariux.cryptotrading.service.TradingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/trades")
@Tag(name = "Trading", description = "Trading APIs")
public class TradeController {

    private final TradingService tradingService;

    public TradeController(TradingService tradingService) {
        this.tradingService = tradingService;
    }

    @PostMapping
    @Operation(summary = "Execute a trade",
            description = "Executes a BUY or SELL trade for the given user and trading pair using the latest aggregated price")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Trade executed successfully"),
            @ApiResponse(responseCode = "400", description = "Validation error or insufficient balance"),
            @ApiResponse(responseCode = "404", description = "User not found"),
            @ApiResponse(responseCode = "503", description = "Price not available")
    })
    public ResponseEntity<TradeResponse> executeTrade(@Valid @RequestBody TradeRequest request) {
        TradeResponse response = tradingService.executeTrade(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    @Operation(summary = "Get trading history",
            description = "Returns the trading history for the given user ordered by most recent first")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Trading history retrieved successfully"),
            @ApiResponse(responseCode = "404", description = "User not found")
    })
    public ResponseEntity<Page<TradeResponse>> getTradingHistory(
            @RequestParam Long userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        // Cap max size to prevent abuse
        size = Math.min(size, 100);
        return ResponseEntity.ok(tradingService.getTradingHistory(userId, page, size));
    }
}
