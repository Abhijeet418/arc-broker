# Arc Broker

A stock broker backend built as a set of microservices in Java. It handles user accounts, order placement, trade execution, portfolio tracking, wallet management, market data streaming, and notifications. Everything runs in Docker containers with a single `docker-compose up`.

## What is this?

This is a backend system for a stock trading platform. A user can register, deposit funds into a virtual wallet, place buy/sell orders, track their portfolio, set up automated trigger orders (GTT), and receive real-time notifications and market data over WebSocket.

There is no frontend in this repo. The gateway exposes a REST API on port 8080 that any client can talk to.

## Services

The system is split into 9 services, each responsible for one thing:

| Service | Port | What it does |
|---|---|---|
| **gateway** | 8080 | Routes all incoming requests to the right service. Validates JWT tokens. Handles CORS. |
| **auth** | 8081 | User registration, login, JWT + refresh tokens, logout, user profiles. |
| **wallet** | 8082 | Virtual wallet with balance, fund locking during orders, top-up, withdrawal, transaction ledger. |
| **order** | 8083 | Places orders on the exchange, manages the order lifecycle, receives trade fill webhooks. |
| **trade** | 8084 | Stores executed trades. Consumes fill events from Kafka. Provides trade history. |
| **portfolio** | 8085 | Tracks positions per ticker, calculates realized and unrealized P&L, manages watchlists. |
| **market-data** | 8086 | Connects to an exchange via SSE, caches prices in Redis, broadcasts to clients over WebSocket. |
| **gtt** | 8087 | Good Till Triggered orders. Monitors prices and auto-places orders when conditions are met. |
| **notification** | 8088 | Listens to Kafka events and pushes notifications to users over WebSocket (STOMP). |

## Tech stack

- Java 21 with virtual threads
- Spring Boot 3.4.3 / Spring Cloud 2024.0.1
- Spring Cloud Gateway (WebFlux)
- Spring Data JPA + Hibernate
- PostgreSQL 16 (single database, one schema per service)
- Redis 7 (caching, JWT blacklist, LTP storage)
- Apache Kafka 3.7.0 in KRaft mode (no Zookeeper)
- Flyway for database migrations
- MapStruct for DTO mapping
- JJWT for token handling
- WebSocket/STOMP for real-time push
- Docker + Docker Compose for local deployment

## How services talk to each other

- **REST** for synchronous calls (e.g., order service locks funds in wallet service before placing an order)
- **Kafka** for async events (e.g., when a trade fills, portfolio and notification services pick it up independently)
- **WebSocket** for pushing real-time data to connected clients (market prices, notifications)

Kafka topics include things like `order-placed`, `order-filled`, `order-cancelled`, `trade-executed`, and `market-data`.

## Database setup

All services share one PostgreSQL instance but each gets its own schema (`auth`, `wallet`, `orders`, `trades`, `portfolio`, `gtt`, `notifications`). Schemas are created automatically on first boot via `scripts/init-schemas.sql`. Each service manages its own tables through Flyway migrations.

## How to run it

### Prerequisites

- Docker and Docker Compose
- Java 21 and Maven (for building)
- An exchange API endpoint (the order and market-data services connect to an external exchange)

### 1. Set up environment variables

Copy the `.env` file and fill in your values:

```
EXCHANGE_BASE_URL=http://your-exchange-api:8080
EXCHANGE_API_KEY=your-api-key
JWT_SECRET=some-secret-at-least-32-characters-long
POSTGRES_USER=broker_admin
POSTGRES_PASSWORD=broker_secret
POSTGRES_DB=broker
```

### 2. Build

```bash
mvn clean package -DskipTests
```

### 3. Start everything

```bash
docker-compose up -d
```

Docker Compose handles the startup order. Postgres, Redis, and Kafka come up first, then the application services follow based on their dependencies.

### 4. Check that it works

Register a user:
```bash
curl -X POST http://localhost:8080/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"you@example.com","password":"Pass@123","fullName":"Your Name"}'
```

Log in:
```bash
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"you@example.com","password":"Pass@123"}'
```

Use the token from the login response to call authenticated endpoints:
```bash
curl http://localhost:8080/api/wallet \
  -H "Authorization: Bearer <your-token>"
```

## API routes

All client requests go through the gateway on port 8080.

**Public (no auth needed):**
- `POST /auth/register`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`
- `POST /webhook/trade` (exchange callbacks)
- `WS /ws/market/**`, `WS /ws/notifications/**`

**Authenticated (JWT required):**
- `/api/orders/**` - place, list, cancel orders
- `/api/wallet/**` - balance, top-up, withdraw, transaction history
- `/api/trades/**` - trade history
- `/api/portfolio/**` - positions, P&L
- `/api/watchlists/**` - create and manage watchlists
- `/api/market-data/**` - LTP, intraday data
- `/api/gtt/**` - create and manage GTT orders
- `/api/notifications/**` - list, read, delete notifications
- `/api/user/profile` - user profile

## Project structure

```
arc-broker/
  docker-compose.yml          # Full local stack definition
  pom.xml                     # Parent POM, manages all modules
  scripts/
    init-schemas.sql           # Creates DB schemas on first Postgres boot
  broker-gateway/              # API gateway
  broker-auth/                 # Authentication and user management
  broker-wallet/               # Wallet and funds
  broker-order/                # Order placement and lifecycle
  broker-trade/                # Trade persistence
  broker-portfolio/            # Portfolio and watchlists
  broker-market-data/          # Real-time market data
  broker-gtt/                  # Good Till Triggered orders
  broker-notification/         # Notification delivery
```

Each service follows the same layout: `src/main/java/com/broker/<service>/` for code, `src/main/resources/application.yml` for config, and `src/main/resources/db/migration/` for Flyway SQL files.

## How orders work

1. User sends a buy or sell request to the order service (through the gateway).
2. Order service calls the wallet service to lock the required funds.
3. Order is sent to the exchange.
4. When the exchange fills the order, it calls back via webhook.
5. Order service updates the order, publishes events to Kafka.
6. Trade service persists the trade.
7. Portfolio service updates the user's positions.
8. Notification service sends a notification.
9. If something goes wrong, funds get unlocked automatically.

## Stopping

```bash
docker-compose down
```

Add `-v` if you want to wipe the database and Kafka data volumes too.
