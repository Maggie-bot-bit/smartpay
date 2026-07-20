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

The Streamlit Payments page now includes a `Checkout & Payment Links` section.

- `Razorpay Order`: creates a Razorpay-compatible checkout order through `POST /api/payments/create-order` and verifies callback data through `POST /api/payments/verify`.
- `Create Link`: creates short SmartPay links such as `/p/{code}` through `POST /api/payment-links`.
- `Pay Link`: lets another logged-in user pay a link through `POST /api/payment-links/{code}/pay`; this creates an idempotent SmartPay transfer and passes through the risk-review workflow.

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
