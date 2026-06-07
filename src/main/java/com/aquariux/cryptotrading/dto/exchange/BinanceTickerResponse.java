package com.aquariux.cryptotrading.dto.exchange;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * Represents a single element of the Binance bookTicker response array.
 * Example: {"symbol":"BTCUSDT","bidPrice":"67000.50","askPrice":"67001.00"}
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class BinanceTickerResponse {

    private String symbol;
    private String bidPrice;
    private String askPrice;
}
