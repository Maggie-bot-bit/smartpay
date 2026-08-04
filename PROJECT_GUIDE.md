# SmartPay — Complete Project Guide

This document explains the entire project from scratch. It assumes you have never seen this codebase before and know nothing about it. By the end you should understand what SmartPay is, how it is built, how money moves through it, how to run it, and where every piece of code lives.

---

## 1. What is SmartPay?

SmartPay is a **digital wallet and payments application**, similar in spirit to apps like Paytm, Google Pay, or Venmo, built as a learning/portfolio project. It is not connected to real banks and does not move real money — but the *engineering* behind it (locking, ledgers, idempotency, risk review) is done the way real payment systems do it.

With SmartPay a user can:

- Register and log in (JWT-based authentication)
- Own one or more **wallet accounts**, each with a balance
- **Send money** to other users by email
- Record personal income/expense **transactions** in a ledger
- Create **payment links** (short URLs like `/p/aB3xK9qZ`) that other users can pay
- Simulate a **Razorpay checkout** (India's popular payment gateway, mocked locally)
- Complete **KYC verification** (identity check with a demo OTP) to unlock higher transfer limits
- Set monthly **budgets** and view **analytics** (spend by category, savings rate, etc.)
- Get a lightweight rule-based **category prediction** ("ML") for transactions

Administrators additionally can:

- Review transfers that were **flagged as risky** (approve or reject them)
- **Reverse** completed transfers (with automatic balance compensation)
- Freeze, activate, or close user accounts

---

## 2. The big picture (architecture)

The system has **two applications** plus supporting infrastructure:

```
                        ┌─────────────────────┐
   Browser ──────────►  │  Nginx gateway :8088│   (Docker only)
                        └─────┬──────────┬────┘
                              │          │
              /api, /p        │          │  everything else
                              ▼          ▼
                   ┌──────────────┐   ┌──────────────────┐
                   │ Spring Boot  │   │ Streamlit frontend│
                   │ backend :8080│◄──│ (Python) :8501    │
                   └──┬────┬───┬──┘   └──────────────────┘
                      │    │   │
                      ▼    ▼   ▼
                Database  Redis  RabbitMQ
             (H2 or Postgres)
```

- **Backend** — a single Java 17 / Spring Boot 3 application (a "modular monolith": one deployable app, internally split into clean domain modules). It exposes a REST API under `/api/**`.
- **Frontend** — a Python Streamlit web app with pages for the dashboard, payments, and KYC/budgets. It talks to the backend over HTTP.
- **Database** — H2 (a file-based database, zero setup) when running locally; PostgreSQL 16 with Flyway migrations when running with Docker.
- **Redis** — optional, used for distributed rate limiting in Docker.
- **RabbitMQ** — optional, receives domain events (e.g. "transfer succeeded") published from an outbox table.
- **Nginx** — optional reverse proxy in Docker that routes API traffic to the backend and page traffic to the frontend.

Everything optional degrades gracefully: run just the backend with zero infrastructure and it still works.

---

## 3. Folder structure

```
smartpay-main/
├── pom.xml                        ← Maven build file (Java dependencies)
├── Dockerfile                     ← Builds the backend container image
├── docker-compose.yml             ← Runs the whole stack (backend, frontend, DB, Redis, RabbitMQ, Nginx)
├── README.md / OVERVIEW.md / SHOWCASE.md / ROADMAP.md   ← Documentation
├── gateway/
│   └── nginx.conf                 ← Reverse proxy routing rules
├── src/
│   ├── main/java/com/smartpay/    ← All backend Java code (see section 4)
│   ├── main/resources/
│   │   ├── application.properties ← All configuration (DB, JWT, limits, toggles)
│   │   └── db/migration/          ← Flyway SQL schema for PostgreSQL
│   └── test/java/com/smartpay/    ← Integration tests
└── streamlit-frontend/
    ├── Home.py                    ← Login/registration page (entry point)
    ├── pages/
    │   ├── 1_Dashboard.py         ← Balances, recent transactions, analytics
    │   ├── 2_Payments.py          ← Transfers, payment links, checkout, risk ops
    │   └── 3_KYC_Budget_AI.py     ← KYC verification, budgets, category prediction
    ├── api_client.py              ← Small HTTP helper that calls the backend
    ├── ui.py                      ← Shared theme/navigation styling
    └── requirements.txt           ← Python dependencies
```

---

## 4. Backend modules explained

All backend code lives in `src/main/java/com/smartpay/`, split by business domain:

| Package | What it does |
|---|---|
| `auth` | User registration, login, token refresh. Passwords hashed with BCrypt. Issues **two JWTs**: a short-lived *access token* (1 h) and a long-lived *refresh token* (7 days). They are typed — a refresh token cannot be used to call APIs and an access token cannot mint new sessions. |
| `security` | The security plumbing: `JwtService` (creates/validates tokens, refuses secrets under 32 chars), `JwtAuthFilter` (reads the `Authorization: Bearer` header on every request), `SecurityConfig` (which URLs are public vs protected, centralized CORS), `RateLimitFilter` (per-IP fixed-window limits on login/transfer/order endpoints, in-memory or Redis-backed, proxy-aware), `CurrentUser` (annotation that injects the logged-in user into controllers). |
| `finance` | Wallet **accounts** (name, type, status, balance) and the **transaction ledger** (immutable CREDIT/DEBIT rows — balances are never edited without a matching ledger record). Also the dashboard aggregation. Account statuses are validated (`ACTIVE`/`FROZEN`/`CLOSED`); an account holding money cannot be closed, and closed is permanent. |
| `payment` | The heart of the system — see section 5. Peer-to-peer transfers, the Razorpay integration, risk review, reversals, and the outbox table. |
| `paymentlink` | Short payment links. Creates an 8-character code, serves a public page at `/p/{code}`, and turns "pay this link" into a normal transfer (so link payments inherit all transfer safety rules). |
| `kyc` | Know-Your-Customer simulation. User submits PAN + phone, receives a demo OTP (`123456`), verifies it. **Verified status matters:** unverified users cannot send transfers above ₹10,000. |
| `budget` | Monthly per-category budget limits (e.g. "FOOD: 8,000 for March 2026"). |
| `analytics` | Spending summaries: income vs expense, savings rate, category breakdown, monthly insights. |
| `admin` | The risk-operations dashboard (counts of flagged/pending/failed transfers) and account freeze/close actions. All endpoints require the `ADMIN` role. |
| `ml` | A rule-based transaction category predictor (keyword matching presented as an ML endpoint — honest demo, no real model). |
| `notification` | A RabbitMQ consumer that logs domain events (stands in for email/push notifications). |
| `platform` | `DemoDataLoader` (seeds the demo users below on startup) and RabbitMQ exchange/queue configuration. |
| `common` | `ApiException` (an exception carrying an HTTP status) and the global exception handler. Internal errors are logged server-side and **never leaked** to API clients; permission failures return proper 403s. |

---

## 5. How money moves (the important part)

### 5.1 A normal transfer

`POST /api/payments/transfer` with `{fromAccountId, recipientEmail, amount, idempotencyKey}`:

1. **Idempotency check** — if a transfer with this `idempotencyKey` already exists, return it unchanged. Retries (double-clicks, network retries) can never move money twice. A unique DB constraint plus a catch-and-refetch handles even *simultaneous* duplicate requests.
2. **Validation** — recipient must exist, must not be yourself, amount must be positive with max 2 decimals, and if the amount exceeds ₹10,000 the sender must be KYC-verified.
3. **Locking** — both the sender's and recipient's accounts are locked with database row locks (`SELECT … FOR UPDATE`), always **in ascending account-ID order** so two concurrent transfers can never deadlock each other.
4. **Checks under lock** — both accounts active, sender has sufficient funds.
5. **Risk decision** — transfers above ₹50,000 (or to a suspicious recipient) are **flagged**: the sender is debited but the money is *held* (status `PENDING`) until an admin reviews it. Normal transfers debit the sender and credit the recipient immediately (status `SUCCESS`).
6. **Ledger** — every movement writes immutable DEBIT/CREDIT ledger rows.
7. **Outbox event** — a JSON event (`transfer.success`, etc.) is written to the `outbox_events` table *in the same database transaction*, then a background job publishes it to RabbitMQ. This is the **outbox pattern**: the event and the money change commit atomically, so you never publish an event for a transfer that rolled back.

### 5.2 Risk review (admin only)

Admins call `GET /api/payments/transfers/pending` to see held transfers, then `POST /api/payments/transfers/{id}/review`:

- **Approve** → recipient is credited, status becomes `SUCCESS`.
- **Reject** → sender is refunded, status becomes `FAILED`.

### 5.3 Reversal (admin only)

`POST /api/payments/transfers/{id}/reverse` undoes a successful transfer: the recipient is debited (must have funds), the sender re-credited, and compensating ledger entries are written. This is **compensation**, the way real systems "undo" money movement — the original records are never deleted.

---

## 6. Complete API reference

All endpoints are prefixed with the backend URL (`http://localhost:8080` locally).

**Public (no login needed)**

| Method & path | Purpose |
|---|---|
| `POST /api/auth/register` | Create account `{fullName, email, password}` — password needs 8+ chars, upper, lower, special |
| `POST /api/auth/login` | Get tokens `{email, password}` |
| `POST /api/auth/refresh` | New tokens from `{refreshToken}` |
| `POST /api/payments/create-order` | Create a (mock) Razorpay checkout order |
| `POST /api/payments/verify` | Verify a Razorpay payment signature |
| `GET /p/{code}` / `GET /api/payment-links/public/{code}` | View a payment link |
| `GET /actuator/health` | Health check |

**Authenticated (send `Authorization: Bearer <accessToken>`)**

| Method & path | Purpose |
|---|---|
| `GET /api/finance/dashboard` | Balances, accounts, recent transactions |
| `POST /api/finance/accounts` | Create an account `{name, type}` |
| `PATCH /api/finance/accounts/{id}/status` | Set `ACTIVE` / `FROZEN` / `CLOSED` |
| `POST /api/finance/transactions` | Record a CREDIT/DEBIT ledger entry |
| `POST /api/payments/transfer` | Send money (see 5.1) |
| `GET /api/payments/transfers` | Your transfer history — filters `status`, `category`, `query` and pagination `page`, `size` |
| `POST /api/payment-links` | Create a payment link |
| `GET /api/payment-links` | List your links |
| `POST /api/payment-links/{code}/pay` | Pay someone's link |
| `GET/POST /api/kyc`, `/api/kyc/submit`, `/api/kyc/verify-otp` | KYC flow (demo OTP `123456`) |
| `GET/POST /api/budgets` | Monthly budgets |
| `GET /api/analytics/*`, `/api/insights/*` | Spending analytics |
| `POST /api/ml/predict-category` | Predict a category from a description |

**Admin only (`ADMIN` role)**

| Method & path | Purpose |
|---|---|
| `GET /api/payments/transfers/pending` | The review queue |
| `POST /api/payments/transfers/{id}/review` | Approve/reject `{approve, note}` |
| `POST /api/payments/transfers/{id}/reverse` | Reverse a successful transfer `{reason}` |
| `GET /api/admin/risk/dashboard` | Risk metrics |
| `PATCH /api/admin/risk/accounts/{id}/status` | Freeze/close any user's account |

---

## 7. How to run it

### Prerequisites

- **Java 17+** and **Maven** for the backend (note: Java 21 recommended for running tests; Mockito's test agent has issues on very new JDKs like 25)
- **Python 3.10+** for the frontend
- **Docker + Docker Compose** only if you want the full stack

### Option A — quickest (backend only, H2 database)

```bash
mvn spring-boot:run
```

- Backend: http://localhost:8080
- H2 database console: http://localhost:8080/h2-console (JDBC URL `jdbc:h2:file:./data/smartpay`, user `sa`, empty password)

### Option B — backend + frontend

```bash
# Terminal 1
mvn spring-boot:run

# Terminal 2
cd streamlit-frontend
pip install -r requirements.txt
API_BASE_URL=http://localhost:8080 streamlit run Home.py
```

Open http://localhost:8501 and log in with a demo user (below).

### Option C — full production-like stack (Docker)

```bash
docker-compose up --build
```

This starts the backend (against PostgreSQL with Flyway migrations), the frontend, Redis, RabbitMQ, and the Nginx gateway.

- Everything through the gateway: http://localhost:8088
- RabbitMQ management UI: http://localhost:15672 (guest/guest)

### Demo users (seeded automatically)

| Email | Password | Role | Purpose |
|---|---|---|---|
| `demo@smartpay.dev` | `password` | USER | Normal user, starts with ₹25,000 |
| `risk@smartpay.dev` | `password` | USER | Sending to this email always flags the transfer for review (the word "risk" triggers the rule) |
| `admin@smartpay.dev` | `password` | ADMIN | Can review, reverse, and manage accounts |

Every new user also gets a "Primary Wallet" with a ₹25,000 demo opening balance.

### Try the core flow in 2 minutes

1. Log in on the Streamlit app as `demo@smartpay.dev`.
2. Payments page → send ₹500 to `risk@smartpay.dev` → it gets **flagged and held**.
3. Log out, log in as `admin@smartpay.dev` → the Pending Review Queue shows the transfer → approve it.
4. Try sending ₹15,000 to anyone → blocked until you complete KYC (KYC page, any PAN/phone, OTP `123456`) → then it works.

### Run the tests

```bash
mvn test
```

34 tests across 8 suites, all running against an in-memory database with the real Spring context:

- `TransferConcurrencyTest` — real thread races: exactly-once movement for duplicate idempotency keys, deadlock-free opposing transfers, no overdrafts under parallel spending
- `TransferEngineTest` — insufficient funds, frozen accounts, ownership checks, amount validation, review refunds, reversal finality
- `SecurityHardeningTest` — token-type enforcement, admin-only risk endpoints, self-transfer rejection, KYC limits, account-close rules
- `PaymentLinkFlowTest` — link creation, public lookup, idempotent payment, self-payment rejection
- `PlatformFeaturesTest` — budgets, analytics, category prediction, KYC ordering, mock Razorpay checkout
- `RateLimitTest` — login throttling returns 429 with rate-limit headers
- `JwtServiceTest` — pure unit tests for token creation/validation
- `SmartPayFlowTest` — original register → login → transfer happy path

---

## 8. Configuration reference

Everything is an environment variable with a safe default (see `src/main/resources/application.properties`):

| Variable | Default | Meaning |
|---|---|---|
| `PORT` | `8080` | Backend port |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | H2 file DB | Database connection |
| `FLYWAY_ENABLED` | `false` | Run SQL migrations (Docker/Postgres sets `true`) |
| `JWT_SECRET` | dev value | Token signing secret — **must be 32+ characters or the app refuses to start** |
| `JWT_ACCESS_TTL_SECONDS` / `JWT_REFRESH_TTL_SECONDS` | `3600` / `604800` | Token lifetimes |
| `CORS_ALLOWED_ORIGINS` | `*` | Comma-separated browser origins allowed to call the API |
| `KYC_UNVERIFIED_TRANSFER_LIMIT` | `10000` | Max single transfer without verified KYC |
| `TRANSFER_RISK_THRESHOLD` | `50000` | Amount above which transfers are held for review |
| `RATE_LIMIT_ENABLED` | `true` | Master switch for rate limiting |
| `LOGIN_RATE_LIMIT_PER_MINUTE` etc. | `5` / `10` / `20` | Per-IP limits for login / transfer / order creation |
| `REDIS_RATE_LIMIT_ENABLED`, `REDIS_HOST` | off | Use Redis so limits are shared across instances |
| `RATE_LIMIT_TRUST_FORWARDED` | `false` | Honor `X-Forwarded-For` (enable only behind a trusted proxy like the bundled Nginx) |
| `RABBITMQ_ENABLED` | `false` | Publish outbox events to RabbitMQ |
| `RAZORPAY_KEY_ID` / `RAZORPAY_KEY_SECRET` | demo values | With demo values, orders are mocked and any non-empty signature verifies. Set real test keys to hit the actual Razorpay API. |

---

## 9. Engineering patterns worth noticing

These are the concepts this project deliberately demonstrates (useful talking points):

- **Idempotent APIs** — retry-safe money movement via idempotency keys + unique constraint
- **Pessimistic locking with ordered acquisition** — correctness under concurrency, without deadlocks
- **Immutable ledger** — balances always explained by an append-only transaction history
- **Outbox pattern** — atomic "save data + emit event" without dual-write inconsistency
- **Compensation** — reversals as new offsetting entries, never edits or deletes
- **Typed JWTs** — separate access/refresh token capabilities
- **Role-based authorization** — method-level `@PreAuthorize` on risk operations
- **Rate limiting** — fixed-window, in-memory or Redis-backed, proxy-aware
- **Resilience** — retry, circuit breaker, and bulkhead (Resilience4j) around the external payment provider, with a graceful fallback
- **Migrations** — Flyway-managed schema for the Postgres deployment
- **Gateway routing** — one public port fronting two services via Nginx

## 10. Known limitations (this is a demo)

- No real bank/UPI integration; Razorpay is mocked unless you supply real test keys
- KYC OTP is hardcoded (`123456`) — no real SMS
- Logout does not revoke tokens (stateless JWTs; refresh tokens are not rotated)
- Users can credit their own wallet via "record transaction" (intentional, for demoing)
- Domain statuses are strings rather than enums; no CI pipeline is included
- Single admin role — a real system would separate risk-ops from super-admin

---

*For a shorter overview see `README.md`; for interview-style deep dives per topic see `SHOWCASE.md`.*
