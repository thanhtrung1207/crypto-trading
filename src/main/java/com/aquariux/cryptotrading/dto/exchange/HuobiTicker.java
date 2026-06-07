package com.aquariux.cryptotrading.dto.exchange;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;

/**
 * Represents a single Huobi ticker entry. Symbols are lowercase (e.g. "btcusdt").
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class HuobiTicker {

    private String symbol;
    private BigDecimal bid;
    private BigDecimal ask;
}
