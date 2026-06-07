package com.aquariux.cryptotrading.dto.exchange;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

/**
 * Represents the Huobi market tickers response.
 * Example: {"status":"ok","data":[{"symbol":"btcusdt","bid":67000.50,"ask":67001.00}, ...]}
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class HuobiResponse {

    private String status;
    private List<HuobiTicker> data;
}
