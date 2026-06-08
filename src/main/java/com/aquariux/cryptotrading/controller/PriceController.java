package com.aquariux.cryptotrading.controller;

import com.aquariux.cryptotrading.dto.response.PriceResponse;
import com.aquariux.cryptotrading.service.PriceCacheService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/prices")
@Tag(name = "Price", description = "Price aggregation APIs")
public class PriceController {

    private final PriceCacheService priceCacheService;

    public PriceController(PriceCacheService priceCacheService) {
        this.priceCacheService = priceCacheService;
    }

    @GetMapping
    @Operation(summary = "Get latest best prices",
            description = "Returns the latest aggregated best bid/ask prices for all supported trading pairs")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Latest prices retrieved successfully")
    })
    public List<PriceResponse> getLatestPrices() {
        // Serve from the in-memory cache instead of querying the DB on every request.
        return priceCacheService.getAllLatestPrices().stream()
                .map(price -> PriceResponse.builder()
                        .tradingPair(price.getTradingPair())
                        .bidPrice(price.getBidPrice())
                        .askPrice(price.getAskPrice())
                        .timestamp(price.getCreatedAt())
                        .build())
                .collect(Collectors.toList());
    }
}
