# Crypto Trading System

A production-ready crypto trading system built with Spring Boot that aggregates real-time prices from multiple exchanges and enables users to trade cryptocurrency pairs.

## Tech Stack

- Java 17
- Spring Boot 3.2.5
- Spring Data JPA + H2 (in-memory database)
- Spring WebFlux (WebClient for non-blocking HTTP calls)
- SpringDoc OpenAPI 3 (Swagger UI)
- Maven
- JUnit 5 + Mockito

## Features

- **Real-time Price Aggregation**: Fetches prices from Binance and Huobi every 10 seconds, stores the best bid/ask prices
- **Trading API**: Buy/Sell ETHUSDT and BTCUSDT pairs at the best aggregated price
- **Wallet Management**: Track multi-currency wallet balances (USDT, BTC, ETH)
- **Transaction History**: View complete trading history

## Prerequisites

- JDK 17+
- Maven 3.8+

## Getting Started

### Build
```bash
mvn clean install
```

### Run
```bash
mvn spring-boot:run
```

The application starts on `http://localhost:8080`

### Access Points
- **Swagger UI**: http://localhost:8080/swagger-ui.html
- **H2 Console**: http://localhost:8080/h2-console (JDBC URL: `jdbc:h2:mem:cryptodb`, username: `sa`, no password)
- **API Docs**: http://localhost:8080/api-docs

## API Documentation

### 1. Get Latest Aggregated Prices
```
GET /api/v1/prices
```
Returns the best bid/ask prices aggregated from Binance and Huobi.

### 2. Execute Trade
```
POST /api/v1/trades
Content-Type: application/json

{
  "userId": 1,
  "tradingPair": "BTCUSDT",
  "type": "BUY",
  "quantity": 0.5
}
```
Supported pairs: `ETHUSDT`, `BTCUSDT`
Supported types: `BUY`, `SELL`

### 3. Get Wallet Balances
```
GET /api/v1/wallets?userId=1
```

### 4. Get Trading History
```
GET /api/v1/trades?userId=1
```

## Architecture

```
┌─────────────────────────────────────────────────────┐
│                   Controllers                        │
│  PriceController │ TradeController │ WalletController│
└────────┬─────────┴────────┬────────┴────────┬───────┘
         │                  │                 │
┌────────▼──────────────────▼─────────────────▼───────┐
│                    Services                          │
│ PriceAggregationService │ TradingService │ WalletSvc│
└────────┬────────────────┬┴───────────────────┬──────┘
         │                │                    │
┌────────▼────────────────▼────────────────────▼──────┐
│                  Repositories (JPA)                   │
│ AggregatedPriceRepo │ WalletRepo │ TransactionRepo   │
└────────┬────────────────┬────────────────────┬──────┘
         │                │                    │
┌────────▼────────────────▼────────────────────▼──────┐
│              H2 In-Memory Database                    │
└─────────────────────────────────────────────────────┘

┌─────────────────────────┐
│  Price Aggregation      │
│  Scheduler (10s)        │
│  ┌───────┐ ┌───────┐   │
│  │Binance│ │ Huobi │   │
│  └───────┘ └───────┘   │
└─────────────────────────┘
```

## Database Schema

| Table | Description |
|-------|-------------|
| users | User accounts |
| wallets | Multi-currency wallet balances per user |
| aggregated_prices | Best bid/ask prices from exchanges |
| trading_transactions | Complete trade history |

## Design Decisions

1. **BigDecimal for all monetary values** — Avoids floating-point precision issues critical in financial systems
2. **WebClient (non-blocking)** — Parallel calls to multiple exchanges without blocking threads
3. **Best Price Aggregation** — Highest bid (for SELL) and lowest ask (for BUY) across exchanges ensures users always get the best deal
4. **@Transactional on trades** — Ensures atomicity of balance updates and transaction recording
5. **Graceful degradation** — If one exchange is down, system continues with the available exchange

## Initial Data

- Default user with ID 1 (`default_user`)
- Initial wallet: 50,000 USDT, 0 BTC, 0 ETH

## Running Tests

```bash
mvn test
```
