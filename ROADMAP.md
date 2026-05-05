# SmartPay Learning & Execution Roadmap

This roadmap is your single source for:
- **Where to learn**
- **What to learn**
- **What to do next**
- **How to become interview-ready with this project**

---

## 0) Goal
Build strong backend depth using **Spring Boot**, then extend to **Cloud** and **DevOps basics**, while using SmartPay as your primary practical project.

---

## 1) Where to Learn

### Spring Boot / Java Backend
- Udemy: *Spring Boot 4, Spring 7 & Hibernate for Beginners* (Chad Darby) — primary structured path
- Spring Official Guides: https://spring.io/guides
- Baeldung: https://www.baeldung.com

### REST API / Security / JWT
- Spring Security docs: https://docs.spring.io/spring-security/reference/
- Baeldung JWT tutorials
- YouTube: Amigoscode, Java Brains, Daily Code Buffer

### JPA / Hibernate / SQL
- Hibernate docs: https://hibernate.org/orm/documentation/
- PostgreSQL docs: https://www.postgresql.org/docs/
- SQL practice: https://www.sqlbolt.com

### Redis / RabbitMQ
- Redis University: https://university.redis.com
- Redis docs: https://redis.io/docs
- RabbitMQ tutorials: https://www.rabbitmq.com/getstarted.html
- TechWorld with Nana (YouTube)

### Cloud (AWS)
- AWS Skill Builder (free)
- YouTube (AWS full courses): freeCodeCamp, TechWorld with Nana

### DevOps
- Docker docs: https://docs.docker.com/get-started/
- GitHub Actions docs: https://docs.github.com/actions
- Nginx basics tutorials

### Frontend + ML integration in this project
- Streamlit docs: https://docs.streamlit.io
- FastAPI docs: https://fastapi.tiangolo.com
- scikit-learn docs: https://scikit-learn.org/stable/user_guide.html

---

## 2) What to Learn (in order)

## Phase A — Spring Boot Essentials (Weeks 1–6)

### Week 1: Core Spring Boot + REST
- IOC/DI basics
- Controllers, services, repositories
- DTOs and validation
- Global exception handling

### Week 2: JPA + Database
- Entity mapping
- Relationships
- Repository queries
- Transactions basics

### Week 3: Security Fundamentals
- Spring Security filter chain
- JWT access token flow
- Refresh token rotation/revocation
- BCrypt password hashing

### Week 4: Fintech Transaction Integrity
- ACID transactions
- Pessimistic locking
- Idempotency keys
- Failure-safe transfer logic

### Week 5: Redis + RabbitMQ
- Budget usage cache pattern
- Queue-based notifications
- Async architecture fundamentals

### Week 6: Testing + hardening basics
- Unit tests + integration tests
- Profile configs (local/prod)
- Migration discipline with Flyway

---

## Phase B — Cloud Basics (Weeks 7–9)

### Week 7
- AWS IAM, EC2, VPC basics
- Deploy Spring Boot app on EC2

### Week 8
- Move DB to RDS PostgreSQL
- Configure environment variables securely

### Week 9
- S3 basics + CloudWatch logs/metrics
- Health checks and runtime diagnostics

---

## Phase C — DevOps Basics (Weeks 10–12)

### Week 10
- Docker image for app and services
- docker-compose orchestration

### Week 11
- CI with GitHub Actions (build/test/package)
- Basic branch checks

### Week 12
- Nginx reverse proxy basics
- Deployment checklist and rollback basics

---

## 3) What To Do Next (Immediate Plan)

## Day 1 (2 hours)
1. Read files in this order:
   - `src/main/java/com/smartpay/controller/AuthController.java`
   - `src/main/java/com/smartpay/service/AuthService.java`
   - `src/main/java/com/smartpay/dto/AuthDtos.java`
   - `src/main/java/com/smartpay/config/SecurityConfig.java`
   - `src/main/java/com/smartpay/security/JwtService.java`
2. Run backend (`local` profile) and Streamlit frontend
3. Test register + login
4. Write 5 bullets: how auth works end-to-end

## Day 2
1. Read:
   - `payment/PaymentController.java`
   - `payment/PaymentService.java`
   - `entity/TransferRecord.java`
2. Test transfer flow using idempotency key
3. Document why duplicate transfers are prevented

## Day 3
1. Read budget + alert flow:
   - `budgeting/BudgetService.java`
   - `notification2/NotificationListener.java`
2. Read KYC flow:
   - `kyc/KycService.java`
3. Test budget create + KYC submit/verify

## Day 4
1. Read AI/ML integration:
   - `insights/InsightsService.java`
   - `ml/MlService.java`
2. Run ML service and test category prediction endpoint

## Day 5
1. Read frontend Streamlit pages
2. Improve one UX piece
3. Prepare a 2-minute project walkthrough

---

## 4) Daily Routine (recommended)
- **45 min** concept learning
- **60 min** implementation in SmartPay
- **15 min** notes and revision

Keep this consistent for 8–12 weeks.

---

## 5) Interview Readiness Milestones

By end of Week 2, you should explain:
- REST architecture in this project
- JPA entity relationships and schema flow

By end of Week 4, you should explain:
- Concurrency-safe transfer handling
- Idempotency and ACID behavior

By end of Week 6, you should explain:
- JWT + refresh strategy
- Why Redis and RabbitMQ were chosen

By end of Week 12, you should explain:
- Local vs production deployment
- CI/CD and cloud deployment flow

---

## 6) SmartPay-Specific Checklist
- [ ] Backend runs with `local` profile
- [ ] Streamlit frontend runs and hits backend APIs
- [ ] Register/login works
- [ ] Account + transaction flow works
- [ ] Transfer flow works with idempotency key
- [ ] Budget and alerts flow validated
- [ ] KYC simulation validated
- [ ] ML prediction endpoint validated
- [ ] README + OVERVIEW reviewed before interview

---

## 7) Final Outcome
If followed consistently, this roadmap gives you:
- Strong Spring Boot backend foundation
- Real project depth (security + fintech + ML)
- Cloud and DevOps basics for deployment credibility
- Better odds for high-quality product/backend interviews
