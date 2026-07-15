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
- Outbox event table, with optional RabbitMQ publishing in Docker.
- H2 local database by default, PostgreSQL via Docker Compose.

## Tech Stack

- Java 17, Spring Boot 3, Spring Security, JPA/Hibernate
- H2 for local demo, PostgreSQL for Docker
- RabbitMQ for async event publishing when enabled
- Redis dependency/config for production cache/rate-limit extension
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

This starts the backend, Streamlit frontend, PostgreSQL, Redis, and RabbitMQ. Docker enables RabbitMQ event publishing with `RABBITMQ_ENABLED=true`.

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

Run tests:

```bash
mvn test
```

## System Design Topics Covered

SmartPay now has real code hooks for REST/network protocols, SQL vs key-value storage, JWT, encryption basics, idempotent POST APIs, database indexing, concurrency control, two-phase locking concepts through row locks, rate limiting, URL shortening, distributed transaction handling through compensation, dual-write handling through the outbox pattern, distributed messaging with RabbitMQ, service discovery/DNS through Docker Compose, and scale-out discussion through stateless services plus Docker.

See `SHOWCASE.md` for a topic-by-topic explanation you can use in a project presentation.
