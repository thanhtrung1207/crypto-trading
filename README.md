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

All endpoints are rooted at `http://localhost:8080`. Request/response bodies are JSON. All monetary and quantity values are serialized as JSON numbers backed by `BigDecimal` on the server (no precision loss).

### Error Response Shape

Every error returned by the API uses a consistent envelope produced by the global exception handler:

```json
{
  "code": "INSUFFICIENT_BALANCE",
  "message": "Insufficient USDT balance. Required: 35000.0000000000, available: 50000",
  "timestamp": "2026-06-08T10:15:30.123"
}
```

| Field | Type | Description |
|-------|------|-------------|
| code | String | Machine-readable error code (see per-endpoint tables) |
| message | String | Human-readable explanation |
| timestamp | LocalDateTime (ISO-8601) | Server time the error was generated |

---

### GET /api/v1/prices — Get Latest Aggregated Prices

Returns the latest best bid/ask price for each supported trading pair, aggregated from Binance and Huobi.

**Request:** No parameters, no body.

**Success Response (200 OK):**
```json
[
  {
    "tradingPair": "BTCUSDT",
    "bidPrice": 67950.12,
    "askPrice": 67955.40,
    "timestamp": "2026-06-08T10:15:20.000"
  },
  {
    "tradingPair": "ETHUSDT",
    "bidPrice": 3540.10,
    "askPrice": 3540.85,
    "timestamp": "2026-06-08T10:15:20.000"
  }
]
```

| Field | Type | Description |
|-------|------|-------------|
| tradingPair | String | `BTCUSDT` or `ETHUSDT` |
| bidPrice | BigDecimal | Best (highest) bid across exchanges — price used for SELL |
| askPrice | BigDecimal | Best (lowest) ask across exchanges — price used for BUY |
| timestamp | LocalDateTime | When this aggregated record was persisted |

> Note: If no aggregation cycle has run yet, this returns an empty array `[]` (HTTP 200), not an error.

---

### POST /api/v1/trades — Execute Trade

Executes a BUY or SELL trade for a user against the latest aggregated price. BUY uses `askPrice`, SELL uses `bidPrice`.

**Request Headers:**
```
Content-Type: application/json
```

**Request Body:**

| Field | Type | Required | Constraints |
|-------|------|----------|-------------|
| userId | Long | Yes | `@NotNull`; must exist in DB |
| tradingPair | String | Yes | `@NotNull`; regex `ETHUSDT|BTCUSDT` |
| type | String | Yes | `@NotNull`; regex `BUY|SELL` |
| quantity | BigDecimal | Yes | `@NotNull`; `@Positive` (must be > 0) |

**Request Example:**
```json
{
  "userId": 1,
  "tradingPair": "BTCUSDT",
  "type": "BUY",
  "quantity": 0.5
}
```

**Success Response (201 Created):**
```json
{
  "id": 1001,
  "tradingPair": "BTCUSDT",
  "type": "BUY",
  "price": 67955.40,
  "quantity": 0.5,
  "totalAmount": 33977.7000000000,
  "createdAt": "2026-06-08T10:16:05.412"
}
```

| Field | Type | Description |
|-------|------|-------------|
| id | Long | Generated transaction ID |
| tradingPair | String | Echoed trading pair |
| type | String | `BUY` or `SELL` |
| price | BigDecimal | Execution price (ask for BUY, bid for SELL) |
| quantity | BigDecimal | Base-currency quantity traded |
| totalAmount | BigDecimal | `price × quantity`, scaled to 10 decimals (HALF_UP) |
| createdAt | LocalDateTime | Transaction timestamp |

**Error Responses:**

| Status | Code | When |
|--------|------|------|
| 400 | VALIDATION_ERROR | Missing/invalid fields (e.g. non-positive quantity, unsupported pair/type) |
| 400 | INSUFFICIENT_BALANCE | Not enough USDT (BUY) or crypto (SELL) balance |
| 404 | USER_NOT_FOUND | `userId` does not exist |
| 503 | PRICE_NOT_AVAILABLE | No aggregated price exists yet for the pair |
| 409 | CONCURRENT_MODIFICATION | Concurrent trade on the same wallet (lock conflict / stale version) — client should retry |
| 500 | INTERNAL_ERROR | Unexpected server error |

---

### GET /api/v1/trades — Get Trading History

Returns the user's trade history, most recent first.

**Request Query Parameters:**

| Param | Type | Required | Description |
|-------|------|----------|-------------|
| userId | Long | Yes | User whose history to fetch |

**Success Response (200 OK):** Array of `TradeResponse` (same shape as the trade execution response).
```json
[
  {
    "id": 1001,
    "tradingPair": "BTCUSDT",
    "type": "BUY",
    "price": 67955.40,
    "quantity": 0.5,
    "totalAmount": 33977.7000000000,
    "createdAt": "2026-06-08T10:16:05.412"
  }
]
```

**Error Responses:**

| Status | Code | When |
|--------|------|------|
| 404 | USER_NOT_FOUND | `userId` does not exist |

---

### GET /api/v1/wallets — Get Wallet Balances

Returns all currency balances for a user.

**Request Query Parameters:**

| Param | Type | Required | Description |
|-------|------|----------|-------------|
| userId | Long | Yes | User whose wallets to fetch |

**Success Response (200 OK):**
```json
[
  { "currencySymbol": "USDT", "balance": 16022.3000000000 },
  { "currencySymbol": "BTC", "balance": 0.5 },
  { "currencySymbol": "ETH", "balance": 0 }
]
```

| Field | Type | Description |
|-------|------|-------------|
| currencySymbol | String | `USDT`, `BTC`, or `ETH` |
| balance | BigDecimal | Current balance for that currency |

**Error Responses:**

| Status | Code | When |
|--------|------|------|
| 404 | USER_NOT_FOUND | `userId` does not exist |

## Sequence Diagrams

### Price Aggregation Flow

```mermaid
sequenceDiagram
    participant Scheduler
    participant Service as PriceAggregationService
    participant Binance
    participant Huobi
    participant DB as H2 Database

    loop Every 10 seconds
        Scheduler->>Service: aggregatePrices()
        par Fetch prices in parallel
            Service->>Binance: GET /api/v3/ticker/bookTicker
            Binance-->>Service: [{symbol, bidPrice, askPrice}]
        and
            Service->>Huobi: GET /market/tickers
            Huobi-->>Service: {data: [{symbol, bid, ask}]}
        end
        Service->>Service: Compare and select best prices
        Note over Service: Best BID = highest across exchanges<br/>Best ASK = lowest across exchanges
        Service->>DB: Save AggregatedPrice (BTCUSDT)
        Service->>DB: Save AggregatedPrice (ETHUSDT)
    end
```

If an exchange call fails or times out (5s), it resolves to an empty result and aggregation proceeds with the remaining exchange (graceful degradation). If both fail, the cycle is skipped and nothing is persisted.

### Trade Execution Flow (BUY example)

```mermaid
sequenceDiagram
    participant User
    participant Controller as TradeController
    participant Service as TradingService
    participant DB as H2 Database

    User->>Controller: POST /api/v1/trades
    Controller->>Controller: Validate request (@Valid)
    Controller->>Service: executeTrade(request)

    activate Service
    Service->>DB: Check user exists
    Service->>DB: Get latest price (AggregatedPrice)
    Service->>Service: Calculate totalAmount = askPrice x quantity
    Service->>DB: Lock and get USDT wallet (SELECT FOR UPDATE)
    Service->>Service: Check USDT balance >= totalAmount

    alt Insufficient balance
        Service-->>Controller: throw InsufficientBalanceException
        Controller-->>User: 400 {code: "INSUFFICIENT_BALANCE"}
    else Sufficient balance
        Service->>DB: Deduct USDT (balance -= totalAmount)
        Service->>DB: Lock and get/create crypto wallet
        Service->>DB: Add crypto (balance += quantity)
        Service->>DB: Save TradingTransaction
        Service-->>Controller: TradeResponse
        Controller-->>User: 201 Created
    end
    deactivate Service
```

> SELL is symmetric: the price used is `bidPrice`, the crypto wallet is debited by `quantity`, and the USDT wallet is credited by `totalAmount`.

### Get Wallet Balance Flow

```mermaid
sequenceDiagram
    participant User
    participant Controller as WalletController
    participant Service as WalletService
    participant DB as H2 Database

    User->>Controller: GET /api/v1/wallets?userId=1
    Controller->>Service: getWalletBalances(userId)
    Service->>DB: Check user exists
    alt User not found
        Service-->>Controller: throw UserNotFoundException
        Controller-->>User: 404 {code: "USER_NOT_FOUND"}
    else User exists
        Service->>DB: findByUserId(userId)
        DB-->>Service: List<Wallet>
        Service-->>Controller: List<WalletResponse>
        Controller-->>User: 200 OK
    end
```

## Concurrency & Locking Strategy

Trading mutates shared wallet balances, so two trades for the same user can race. The system defends against this with a layered strategy.

### The TOCTOU race condition

A naive trade does: **read** balance → **check** sufficiency → **write** new balance. Between the check and the write (Time-Of-Check to Time-Of-Use), a concurrent trade can also read the same balance and both transactions decide they have enough funds. The result is a **lost update** and a wallet that can go negative or overdraw.

### Defense 1 — Pessimistic locking (SELECT ... FOR UPDATE)

[TradingService](src/main/java/com/aquariux/cryptotrading/service/TradingService.java) reads wallets through `findByUserIdAndCurrencySymbolForUpdate`, which issues a `SELECT ... FOR UPDATE`. This acquires a row-level write lock for the duration of the `@Transactional` method. A second concurrent trade touching the same wallet row **blocks** until the first transaction commits, then reads the already-updated balance — eliminating the TOCTOU window.

### Defense 2 — Optimistic locking (@Version) as a safety net

The `Wallet` entity carries a `@Version` column. Even if a write slips through without holding the row lock (e.g. an unlocked code path or a different access pattern), JPA detects a stale version on flush and throws `ObjectOptimisticLockingFailureException`, aborting the transaction rather than persisting a lost update.

### What the client sees on conflict

When a lock cannot be acquired or a stale version is detected, [GlobalExceptionHandler](src/main/java/com/aquariux/cryptotrading/exception/GlobalExceptionHandler.java) maps `ObjectOptimisticLockingFailureException`, `PessimisticLockingFailureException`, and `CannotAcquireLockException` to:

```
HTTP 409 Conflict
{ "code": "CONCURRENT_MODIFICATION", "message": "...Please retry." }
```

The operation is **safe to retry** — no partial state is committed because the whole trade runs in a single transaction.

### Deadlock note (BUY vs SELL)

A BUY and a SELL on the same pair lock the USDT and crypto wallets in opposite orders, so they can deadlock. The database detects the deadlock and aborts one transaction; that request surfaces as `409 CONCURRENT_MODIFICATION` and the client simply retries. (A further hardening would be to always lock wallets in a deterministic order, e.g. by currency symbol.)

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
