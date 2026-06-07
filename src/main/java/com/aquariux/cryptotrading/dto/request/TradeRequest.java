package com.aquariux.cryptotrading.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class TradeRequest {

    @NotNull(message = "userId is required")
    private Long userId;

    @NotNull(message = "tradingPair is required")
    @Pattern(regexp = "ETHUSDT|BTCUSDT", message = "Only ETHUSDT and BTCUSDT pairs are supported")
    private String tradingPair;

    @NotNull(message = "type is required")
    @Pattern(regexp = "BUY|SELL", message = "Type must be BUY or SELL")
    private String type;

    @NotNull(message = "quantity is required")
    @Positive(message = "Quantity must be positive")
    private BigDecimal quantity;
}
