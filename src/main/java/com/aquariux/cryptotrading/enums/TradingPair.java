package com.aquariux.cryptotrading.enums;

public enum TradingPair {
    ETHUSDT("ETH"),
    BTCUSDT("BTC");

    private final String baseCurrency;

    TradingPair(String baseCurrency) {
        this.baseCurrency = baseCurrency;
    }

    public String getBaseCurrency() {
        return baseCurrency;
    }
}
