# SmartPay

SmartPay is a portfolio-ready fintech backend and Streamlit frontend demo. The backend is a Spring Boot modular monolith that implements real payment, wallet, ledger, auth, KYC, budgeting, analytics, risk review, outbox, and payment-link flows while staying easy to run locally.

## What Works

- JWT auth with BCrypt password hashing.
- Demo users loaded automatically.
- Wallet accounts with immutable transaction ledger rows.
- Idempotent money transfers with pessimistic row locks.
- Risk-flagged transfers, admin review, reversal, and compensation.
- Razorpay-compatible order creation and payment verification endpoints.
- Short payment links with public `/p/{code}` URLs.
- KYC submission and OTP verification.
- Budgets, dashboard analytics, and lightweight ML/category prediction endpoints.
- Fixed-window rate limiting for login and transfers.
- Redis-backed rate limiting when Docker enables Redis.
- Resilience4j retry, circuit breaker, and bulkhead around Razorpay order creation.
- Flyway database migration for the PostgreSQL showcase run.
- Outbox event table, with optional RabbitMQ publishing in Docker.
- Nginx gateway that routes `/api/**`, `/p/**`, and frontend traffic.
- H2 local database by default, PostgreSQL via Docker Compose.

## Tech Stack

- Java 17, Spring Boot 3, Spring Security, JPA/Hibernate
- H2 for local demo, PostgreSQL for Docker
- RabbitMQ for async event publishing when enabled
- Redis for distributed rate limiting and cache-ready extension points
- Flyway for database migrations
- Resilience4j for retry, circuit breaker, and bulkhead patterns
- Nginx gateway/reverse proxy in Docker
- Streamlit frontend
- Maven, Docker, Docker Compose

## Run Backend Locally

```bash
mvn spring-boot:run
```

Backend: `http://localhost:8080`

H2 console: `http://localhost:8080/h2-console`

JDBC URL: `jdbc:h2:file:./data/smartpay`

Demo users:

- `demo@smartpay.dev` / `password`
- `risk@smartpay.dev` / `password`
- `admin@smartpay.dev` / `password`

## Run Frontend Locally

Start the backend first, then open the Streamlit dashboard:

```bash
cd streamlit-frontend
API_BASE_URL=http://localhost:8080 streamlit run Home.py
```

Frontend: `http://localhost:8501`

Use the **Payments** page to create accounts, record transactions, send wallet transfers, create payment links, simulate Razorpay checkout orders, verify payments, review risky transfers, and reverse successful transfers.

### Streamlit Cloud note

Streamlit Cloud can run only the Streamlit frontend. It does **not** automatically start the Spring Boot backend from this repo. If you deploy the frontend on Streamlit Cloud, deploy the backend separately first, then add this secret in Streamlit Cloud:

```toml
API_BASE_URL = "https://your-smartpay-backend-url"
```

Do not use `http://localhost:8080` on Streamlit Cloud; there, `localhost` points to the Streamlit container, not your Spring Boot app.

If your backend is on Render free tier, the first request may take 30-60 seconds because the service sleeps when idle. Wait for it to wake up, then retry login/register. The backend disables Redis health checks by default so `/actuator/health` can stay healthy even when Redis is not attached.

## Run With Docker

```bash
docker-compose up --build
```

This starts the backend, Streamlit frontend, PostgreSQL, Redis, RabbitMQ, and an Nginx gateway.

- Gateway: `http://localhost:8088`
- Backend direct: `http://localhost:8080`
- Streamlit direct: `http://localhost:8501`
- RabbitMQ management: `http://localhost:15672`

Docker enables Flyway, Redis-backed rate limiting, and RabbitMQ event publishing.

## Smoke Test

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"demo@smartpay.dev","password":"password"}' \
  | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')

curl http://localhost:8080/api/finance/dashboard \
  -H "Authorization: Bearer $TOKEN"
```

Create a payment link:

```bash
curl -X POST http://localhost:8080/api/payment-links \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"destinationAccountId":1,"amount":499,"currency":"INR","description":"Demo payment link"}'
```

## Payment Flows

The Streamlit Payments page includes a complete `Checkout & Payment Links` section for demoing real fintech workflows end-to-end.

### 1. Razorpay-style checkout

- Create a checkout order through `POST /api/payments/create-order`.
- Verify callback/payment data through `POST /api/payments/verify`.
- In local demo mode, SmartPay returns mock Razorpay-compatible order IDs and accepts non-empty demo signatures.

### 2. SmartPay payment links

- Create short links such as `/p/{code}` through `POST /api/payment-links`.
- View link metadata through `GET /api/payment-links/public/{code}` or `/p/{code}`.
- Pay a link through `POST /api/payment-links/{code}/pay`.
- Link payments create idempotent SmartPay transfers and still pass through the risk-review workflow.

### 3. Wallet / user-to-user transfers

- Send money from one wallet account to another user by email through `POST /api/payments/transfer`.
- Transfers use idempotency keys, account row locks, ledger entries, risk flags, review approval/rejection, and reversal support.

### Verified payment smoke check

The payment section was manually smoke-tested locally with:

- Demo user login
- Razorpay/mock order creation
- Mock payment verification
- Payment link creation
- Public payment link lookup
- Payment link payment from another user
- Payment link listing

The local smoke check completed with `ALL_PAYMENT_CHECKS_PASSED`.

Local runs use `demo_key_id` and `demo_key_secret`, so Razorpay order creation is mocked and verification accepts any non-empty signature. To call Razorpay for real, start the backend with:

```bash
RAZORPAY_KEY_ID=rzp_test_xxxxx \
RAZORPAY_KEY_SECRET=your_secret \
mvn spring-boot:run
```

Run tests:

```bash
mvn test
```

## System Design Topics Covered

SmartPay now has real code hooks for REST/network protocols, SQL vs key-value storage, JWT, encryption basics, idempotent POST APIs, database indexing, concurrency control, two-phase locking concepts through row locks, Redis-backed rate limiting, URL shortening, Flyway migrations, distributed transaction handling through compensation, dual-write handling through the outbox pattern, distributed messaging with RabbitMQ/DLQ, reverse proxy/API gateway routing with Nginx, service discovery/DNS through Docker Compose, resilience patterns with Resilience4j, and scale-out discussion through stateless services plus Docker.

See `SHOWCASE.md` for a topic-by-topic explanation you can use in a project presentation.
