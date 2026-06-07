package com.aquariux.cryptotrading.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeResponse {

    private Long id;
    private String tradingPair;
    private String type;
    private BigDecimal price;
    private BigDecimal quantity;
    private BigDecimal totalAmount;
    private LocalDateTime createdAt;
}
