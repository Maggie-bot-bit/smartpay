# SmartPay Backend Showcase

This version is a functioning Spring Boot backend for a fintech/payment showcase. It keeps the codebase as a modular monolith so it is easy to run locally, while still demonstrating the system-design patterns you can explain in interviews.

## Run Locally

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

## Main Modules

- `auth`: registration, login, refresh token, BCrypt password hashing, JWT access tokens.
- `finance`: accounts, wallet balances, transaction ledger, dashboard.
- `payment`: Razorpay-compatible order API, idempotent transfers, risk review, reversal, outbox events.
- `notification`: RabbitMQ consumer for transfer/payment/kyc events, with dead-letter queue wiring.
- `paymentlink`: short payment URLs such as `/p/{code}` backed by unique indexed codes.
- `kyc`: KYC submission and OTP verification flow.
- `budget`: monthly category budgets.
- `analytics`: dashboard summaries and monthly insights.
- `admin`: risk dashboard and account controls.
- `ml`: lightweight category prediction endpoint for the frontend demo.

## Topic Coverage

- Network protocols: REST/HTTP APIs and JSON contracts.
- CAP theorem: PostgreSQL-style consistency for money movement; Redis/RabbitMQ are documented as availability/scaling extensions.
- Microservices patterns: modular domains, API boundaries, outbox events, service-ready package structure.
- Scale from zero to million: stateless JWT backend, cache-ready reads, async outbox, Docker support.
- Consistent hashing: explain as the next scaling step for sharding payment-link codes across Redis nodes.
- URL shortening: implemented with `/api/payment-links` and public `/p/{code}` payment links.
- Back-of-envelope estimation: use transfer volume, ledger writes, cache size, and queue throughput.
- Key-value DB: Redis-backed rate limiter is enabled in Docker; Redis is also the extension point for idempotency and dashboard caches.
- SQL vs NoSQL: H2/PostgreSQL-compatible JPA for ledger; Redis for ephemeral fast data.
- Rate limiter: login, transfer, and payment-order APIs use a fixed-window limiter with `X-RateLimit-*` headers; Docker switches it to Redis so limits work across backend replicas.
- Idempotent POST API: transfers use `idempotencyKey` and return the previous result on retry.
- High availability: stateless services can run behind a load balancer; DB and Redis need managed HA in production.
- Distributed messaging queue: `outbox_events` table plus scheduled RabbitMQ publisher to `smartpay.events` when `RABBITMQ_ENABLED=true`; notification queue includes a DLQ.
- Proxy/reverse proxy/API gateway: `gateway/nginx.conf` routes `/api/**`, `/p/**`, `/actuator/**`, and frontend traffic through one entry point.
- Load balancer: the Nginx upstream can be expanded to multiple `app` replicas or replaced by ALB/Kubernetes Service.
- Distributed cache: use cache-aside for dashboard and KYC reads.
- Distributed transactions: transfer flow demonstrates saga-style compensation through review/reversal.
- Database indexing: Flyway creates indexes on email, account owner, transaction category, transfer status, idempotency key, outbox published state, and payment-link code.
- Concurrency control: wallet transfer uses pessimistic row locks (acquired in deterministic ID order to prevent deadlocks) plus JPA version fields — and `TransferConcurrencyTest` proves it with real thread races.
- Two-phase locking: database row locks in transfer service are the practical place to explain it.
- OAuth 2.0: dependencies are not added yet; extend `auth` with Spring OAuth client for Google/GitHub login.
- Encryption: BCrypt passwords, JWT HMAC signing, secret-based config, masked KYC data.
- JWT explained: login issues access and refresh tokens; requests use `Authorization: Bearer`.
- Thundering herd: rate limiting is implemented; add TTL jitter/request coalescing around analytics cache for the next demo.
- Service discovery/DNS: Docker Compose service names are the local version.
- Common attacks: hardened basics include password hashing and token auth; production should add stricter CORS, CSRF strategy, audit logs, and secret rotation.
- Dual write problem: solved with the outbox table pattern.
- Client-side load balancer: optional later with Spring Cloud LoadBalancer.
- Bulkhead/retry/circuit breaker: Resilience4j protects Razorpay order creation with retry, circuit breaker, and bulkhead policies.
- Flyway migrations: `src/main/resources/db/migration/V1__smartpay_schema.sql` makes the PostgreSQL schema explicit for demos.

## Test Suite (interview talking points)

Run everything with `mvn test` — 34 tests across 8 suites against a real Spring context and in-memory H2.

The most interesting things to walk someone through:

- **Concurrency proofs, not claims** (`TransferConcurrencyTest`): three tests fire real threads at the transfer engine through a `CountDownLatch` start gun. They demonstrate exactly-once money movement for a racing duplicate idempotency key, deadlock-free opposing transfers (this fails if you remove the ordered lock acquisition in `TransferService.lockPair`), and overdraft impossibility when 10 threads drain one wallet — exactly 5 of the 5,000-rupee spends succeed from a 25,000 balance, final balance 0.00.
- **Defense in depth is visible in the logs**: when duplicate transfers race, the losers hit either the `transfers.idempotency_key` or the `transactions.reference_number` unique constraint, get translated to `DataIntegrityViolationException`, and are resolved to the already-committed transfer. The DB constraints are the last line of defense behind the application checks.
- **Security invariants** (`SecurityHardeningTest`, `JwtServiceTest`): token-type confusion (using an access token as a refresh token or vice versa) is rejected, risk operations 403 for non-admins, and the JWT service refuses to start with a weak secret.
- **Money-path edge cases** (`TransferEngineTest`): review-rejection refunds, reversal finality, cross-user account access attempts, and validation of malformed amounts.
- **A found bug as evidence the tests work**: the concurrency suite caught a stale-entity bug where the recipient's account was loaded before being locked, so Hibernate returned the cached (stale) copy after acquiring the lock and the optimistic version check exploded under contention. The fix (fetch the ID only, then lock) is documented in `TransferService`.

## Useful Smoke Commands

```bash
curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"demo@smartpay.dev","password":"password"}'
```

Use the returned `accessToken`:

```bash
curl http://localhost:8080/api/finance/dashboard \
  -H "Authorization: Bearer $TOKEN"
```

Through the gateway:

```bash
curl http://localhost:8088/api/finance/dashboard \
  -H "Authorization: Bearer $TOKEN"
```

```bash
curl -X POST http://localhost:8080/api/payments/transfer \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"fromAccountId":1,"recipientEmail":"risk@smartpay.dev","amount":1000,"category":"TRANSFER","description":"demo","idempotencyKey":"demo-001","paymentMethod":"UPI"}'
```

```bash
curl -X POST http://localhost:8080/api/payment-links \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"destinationAccountId":1,"amount":499,"currency":"INR","description":"Demo payment link"}'
```

```bash
mvn test
```
