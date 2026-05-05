# SmartPay Overview

## What is SmartPay?
SmartPay is an AI-powered personal finance and payments platform built as a full-stack fintech project. It combines secure backend APIs, transaction processing, budgeting, analytics, risk operations, and ML-assisted insights in one system.

## Project Goals
- Build a realistic fintech-grade architecture for academics and interviews
- Demonstrate secure authentication, payment integrity, and operational controls
- Show practical usage of Redis, RabbitMQ, Flyway, and ML integration
- Deliver a responsive frontend experience via Streamlit

## Key Features

### 1) Authentication & Session Security
- User registration and login
- JWT access tokens
- Refresh token rotation and revocation
- Password hashing with BCrypt
- Auth endpoint rate limiting
- Role-aware admin protection for `/api/admin/**`

### 2) Finance Core
- Create financial accounts (wallet/bank/card/savings)
- Account status controls (`ACTIVE`, `FROZEN`, `CLOSED`)
- Add credit/debit transactions
- Dashboard with balance, account count, transaction count
- Searchable transaction history with status/category/reference filters

### 3) Payments Module
- User-to-user transfer
- Account ownership validation
- Balance checks
- Pessimistic locking for concurrency safety
- Idempotency key to prevent duplicate transfer effects
- Transfer lifecycle states: `PENDING`, `SUCCESS`, `FAILED`, `REVERSED`
- Reversal/refund flow for successful transfers
- Searchable transfer history with status/category/query filters

### 4) KYC + Transfer Controls
- PAN + phone submission
- OTP-based verification flow
- KYC status lifecycle (pending/verified/rejected)
- KYC-based single-transfer and daily transfer limits
- High-risk transfer detection and manual review queue

### 5) Risk Operations / Admin Flow
- Risk dashboard for flagged and pending transfers
- Case detail endpoint for suspicious transfers
- Freeze/unfreeze/close account actions from risk workflow
- Case notes and review notes for manual operations

### 6) Budgeting & Notifications
- Monthly category budgets
- Redis-based usage tracking
- 80% budget threshold alerts
- RabbitMQ queue-based notifications for:
  - budget alerts
  - transfer pending review
  - transfer success/failure
  - transfer reversal
  - account status change

### 7) Phase 2 Analytics APIs
- Monthly cashflow summary (`/api/analytics/summary`)
- Multi-month trend endpoint (`/api/analytics/trend`)
- Category-wise expense breakdown (`/api/analytics/categories`)
- Top merchant spend analysis (`/api/analytics/top-merchants`)
- Recurring expense detection (`/api/analytics/recurring-expenses`)
- Combined dashboard payload (`/api/analytics/dashboard`)

### 8) Smarter Insights Layer
- Monthly insight endpoint enriched using analytics data instead of only recent transactions
- Month-over-month spending change detection
- Top category and recurring expense narrative
- Pending transfer operational context in insights
- Practical financial guidance based on savings rate and concentration of spend

### 9) AI / ML Layer
- Monthly spending insights endpoint
- Claude API hook (with local fallback)
- Separate ML microservice (FastAPI)
- Category prediction endpoint (`/api/ml/predict-category`)
- Training pipeline with evaluation metrics + exported `metrics.json`

## Architecture
- **Backend:** Spring Boot (Java 17)
- **Database:** PostgreSQL (prod profile), H2 (local profile)
- **Caching/State:** Redis
- **Messaging:** RabbitMQ
- **Migrations:** Flyway
- **Frontend:** Streamlit
- **ML Service:** FastAPI + scikit-learn
- **DevOps:** Docker + Docker Compose + GitHub Actions

## Cleanup / Stabilization Notes
A cleanup pass has been started to reduce duplicate legacy modules in the codebase:
- Primary runtime path now uses the `entity` / `repository` / `service` / `controller` / `security` stack
- Legacy duplicate packages (`auth`, `notification2`, `analytics2`) were converted into placeholders so they no longer conflict with active runtime scanning
- `SmartPayBackendApplication` now points to the active package set

## Security Status
### Implemented
- JWT + refresh rotation
- BCrypt hashing
- Auth throttling
- Audit logging with request IDs
- Transfer integrity controls (locking + idempotency)
- KYC-based transfer limits
- Account freeze / close restrictions
- Risk review and manual approval flow
- Notification events for payment lifecycle changes
- Admin-only protection for `/api/admin/**`

### Required before real-money production
- Secrets manager / vault integration
- Real KYC/OTP providers
- 2FA and transaction signing
- Stronger fraud scoring and anomaly detection
- Pen testing and compliance hardening

## Intended Use
- Academic major/minor project
- Fintech portfolio project
- Interview-ready demonstration of backend and system design depth

## Running Modes
- **Local Dev (recommended for quick run):** `local` profile with H2
- **Production-like:** Postgres + Redis + RabbitMQ + Flyway

## Fast Testing Checklist

### 1) Start services
#### Backend
```powershell
cd C:\Users\HP\OneDrive\Desktop\smartpay
$env:SPRING_PROFILES_ACTIVE="local"
mvn spring-boot:run
```

#### Frontend
```powershell
cd C:\Users\HP\OneDrive\Desktop\smartpay\streamlit-frontend
.\.venv\Scripts\Activate.ps1
python -m streamlit run Home.py
```

#### Optional ML service
```powershell
cd C:\Users\HP\OneDrive\Desktop\smartpay\ml-service
python -m pip install -r requirements.txt
uvicorn app.main:app --host 0.0.0.0 --port 8000
```

### 2) Auth test
- register new user
- login
- logout
- login again

Check:
- token works
- pages open after login
- logout clears session

### 3) Account test
On Payments page:
- create 2 accounts
- create one `WALLET`
- create one `BANK`

Check:
- account list updates
- account status shows `ACTIVE`

### 4) Transaction test
Record:
- 1 credit transaction
- 2 debit transactions

Check:
- balance updates correctly
- recent transactions show
- dashboard metrics update
- analytics summary changes

### 5) Transfer test
Create a transfer with:
- valid account
- recipient email
- payment method
- idempotency key

Check:
- transfer created
- status is `SUCCESS` or `PENDING`
- transfer history shows it
- reference number appears

### 6) Pending review flow
Try a higher/riskier transfer so it gets flagged.

Check:
- transfer status becomes `PENDING`
- pending review queue shows it
- approve it from review panel
- or reject it

Verify:
- approved → status becomes `SUCCESS`
- rejected → status becomes `FAILED`

### 7) Reversal test
Reverse a successful transfer.

Check:
- status becomes `REVERSED`
- balances change back
- reversal reference number appears

### 8) Account freeze test
Freeze an account.

Check:
- new transfer from that account is blocked
- transaction creation is blocked
- unfreeze works
- close only works when balance is 0

### 9) KYC test
On KYC page:
- submit PAN + phone
- verify OTP

Check:
- KYC status changes
- higher transfer limits should make sense after verification

### 10) Budget test
Create a monthly budget.

Then do debit transactions in that category.

Check:
- budget saves
- expense tracking works
- threshold alert should be triggered in logs/queue flow

### 11) Analytics test
On Dashboard / AI page verify:
- summary loads
- trend chart loads
- category breakdown loads
- top merchants appear
- recurring expenses appear if repeated transactions exist

### 12) Insights test
Open AI Insights.

Check:
- insight text appears
- includes:
  - top category
  - savings rate
  - recurring expense note
  - pending transfer note

### 13) ML test
Test category prediction with:
- Swiggy / food text
- Uber / travel text
- electricity bill
- Netflix subscription

Check:
- category predictions look reasonable

### 14) Admin test
For admin endpoints:
- make one user role `ADMIN` in DB
- login again
- open risk/admin panel

Check:
- dashboard loads
- flagged transfers show
- account freeze action works

### 15) Final smoke test
Make sure these pages all load:
- Home
- Dashboard
- Payments
- KYC/Budget/AI

And check:
- no crash on refresh
- no API 500 errors
- forms submit correctly
- charts render properly

## Common Debug Areas
If something breaks, the most likely causes are:
- old backend class conflicts
- missing DB migration run
- auth token role mismatch
- frontend expecting field names slightly different from backend
- RabbitMQ/Redis not available locally
- ML service not running

---
For setup and commands, refer to `README.md`.
