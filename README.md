# TalentFlow — Enterprise Talent Acquisition and Candidate Pipeline Orchestration Engine

TalentFlow is a production-grade, enterprise talent acquisition and recruitment orchestration SaaS platform built on a Service-Oriented Architecture (SOA). The platform features an automated 7-stage candidate progression pipeline, role-based workflows for Recruiters, HR Managers, Interviewers, Candidates, and Administrators, centralized Netflix Eureka service discovery, Spring Cloud API Gateway load-balanced routing (`lb://`), stateless JWT authentication with Role-Based Access Control (RBAC), and MySQL 8.0 persistence per service.

---

## 1. System Topology & Microservices

```text
                                  +------------------------------+
                                  |    React 18 + Vite Frontend  |
                                  |   (Port 5173 / Tailwind UI)  |
                                  +--------------+---------------+
                                                 | HTTP / REST + Bearer JWT
                                                 v
                                  +------------------------------+
                                  |     Spring Cloud Gateway     |
                                  | (Port 8080 / JWT & lb://)    |
                                  +--------------+---------------+
                                                 |
                                                 v Service Discovery (Eureka Client)
                                  +------------------------------+
                                  |    Netflix Eureka Registry   |
                                  |   (EUREKA-SERVER Port 8761)  |
                                  +--------------+---------------+
                                                 |
     +-------------------+-------------------+---+-------------------+-------------------+-------------------+-------------------+
     |                   |                   |                       |                   |                   |                   |
     v                   v                   v                       v                   v                   v                   v
+----------+       +-----------+       +-----------+           +-----------+       +-----------+       +-----------+       +--------------+
|   AUTH   |       | CANDIDATE |       |    JOB    |           |APPLICATION|       | PIPELINE  |       | INTERVIEW |       | NOTIFICATION |
| SERVICE  |       |  SERVICE  |       |  SERVICE  |           |  SERVICE  |       |  SERVICE  |       |  SERVICE  |       |   SERVICE    |
|  (8081)  |       |  (8082)   |       |  (8083)   |           |  (8084)   |       |  (8085)   |       |  (8086)   |       |    (8087)    |
+----------+       +-----------+       +-----------+           +-----------+       +-----------+       +-----------+       +--------------+
     |                   |                   |                       |                   |                   |                   |
     v                   v                   v                       v                   v                   v                   v
talent_auth_db   talent_candidate_db   talent_job_db       talent_application_db talent_pipeline_db talent_interview_db  talent_notification_db
```

### Microservice Registry & Technologies:
- **Core Stack:** Java 21, Spring Boot 3.2.5, Spring Cloud 2023.0.1 (Netflix Eureka & Gateway), Spring Security + JJWT 0.11.5 (`HS256`, BCrypt), Spring Data JPA / Hibernate (`MySQLDialect`), Bean Validation (`jakarta.validation`), MySQL 8.0 (`mysql-connector-j`), React 18 + Vite + Tailwind CSS, JUnit 5 + Mockito + MockMvc.

1. **`EUREKA-SERVER` (Port 8761)**: Netflix Eureka Service Registry providing dynamic instance registration and health heartbeats.
2. **`API-GATEWAY` (Port 8080)**: Reverse proxy entry point using Eureka `lb://` discovery routes, CORS configuration, JWT authentication & RBAC pre-filtering, and `GlobalGatewayExceptionHandler` (`503 Service Unavailable` / `504 Gateway Timeout`).
3. **`AUTH-SERVICE` (Port 8081)**: User registration, BCrypt password hashing, signed JWT issuance, and RBAC-protected user CRUD (`/api/auth/**`).
4. **`CANDIDATE-SERVICE` (Port 8082)**: Candidate profiles, resumes, skill matrix search, and status tracking (`/api/candidates/**`).
5. **`JOB-SERVICE` (Port 8083)**: Requisition management, salary bands, search/filtering, and department categorization (`/api/jobs/**`).
6. **`APPLICATION-SERVICE` (Port 8084)**: Candidate-job application CRUD with Eureka inter-service validation (`CANDIDATE-SERVICE`, `JOB-SERVICE`), duplicate `409 Conflict` prevention, and resilient `503` handling (`/api/applications/**`).
7. **`PIPELINE-SERVICE` (Port 8085)**: 7-stage candidate lifecycle state machine with immutable stage audit logging (`pipeline_history`), Kanban board, analytics, candidate stage notifications, and CRUD (`/api/pipeline/**`).
8. **`INTERVIEW-SERVICE` (Port 8086)**: Interview scheduling & rescheduling (`PUT /api/interviews/{id}/reschedule`), MySQL InnoDB pessimistic row-lock interviewer double-booking prevention, competency evaluation scorecards, cancellation notifications, and CRUD (`/api/interviews/**`).
9. **`NOTIFICATION-SERVICE` (Port 8087)**: Platform & candidate status notifications (`/api/notifications/**`, `/api/notifications/status`), backend JWT + candidate ownership enforcement (`401`/`403`), and Gmail SMTP transactional email dispatch (`/api/notifications/email/otp`, `/api/notifications/status`).

### Key Implemented Features:
- **Interview Scheduling & Candidate Status Notifications:** Recruiter/HR interview creation, rescheduling, cancellation, scorecard evaluation, and application/pipeline status changes automatically notify candidates in-app (and via Gmail SMTP when configured), while MySQL row-locking (`interviewer_schedule_locks` + `PESSIMISTIC_WRITE`) prevents concurrent interviewer double-booking (`409 Conflict`).
- **Forgot Password with Email OTP Verification:** Rate-limited 6-digit OTP flow across `auth-service`, `notification-service`, and React UI (`/forgot-password`).

---

## 2. Seed Credentials & Role-Based Workspaces

Default password for seeded system accounts: `password123`

| Email | Role | Accessible Workspace & Capabilities |
| :--- | :--- | :--- |
| `recruiter@company.com` | `RECRUITER` | Recruiter Dashboard, Requisitions, Talent Directory, Applications Review, Pipeline Kanban (Stage Moves), Interview Scheduling |
| `hr@company.com` | `HR_MANAGER` | Strategic HR Dashboard, Bottleneck Analytics, Recruiter Workload Matrix, Final Decision Authority (`SELECTED` / `REJECTED`) |
| `interviewer@company.com` | `INTERVIEWER` | Evaluation Center, Assigned Schedule, Competency Scorecard Form, Rating Submissions |
| `candidate.portal@test.com` | `CANDIDATE` | Candidate Career Portal, Job Marketplace, Multi-filter Search, 1-Click Apply, Stage Stepper Application Tracker, Profile Health |
| `admin@company.com` | `ADMIN` | System Governance, Live Microservice Mesh Monitor, User RBAC Management, Compliance Audit Trail |

---

## 3. Environment & MySQL 8.0 Database Configuration

Secrets and database credentials are **externalized** (never hardcoded in `application.yml`).

### Step A: Configure `.env` (or OS Environment Variables)
1. Copy `.env.example` to `.env` in the repository root (already gitignored):
   ```powershell
   Copy-Item .env.example .env
   ```
2. Edit `.env` with your local MySQL 8.0 credentials and a strong 256-bit `JWT_SECRET`:
   ```properties
   DB_HOST=localhost
   DB_PORT=3306
   DB_USERNAME=root
   DB_PASSWORD=your_mysql_password
   JWT_SECRET=your-256-bit-jwt-secret-key-at-least-32-characters-long
   JWT_EXPIRATION_MS=86400000
   EUREKA_CLIENT_SERVICEURL_DEFAULTZONE=http://localhost:8761/eureka/
   ```

### Step B: Database Setup & MySQL Workbench Verification
Each microservice automatically creates its schema on startup (`createDatabaseIfNotExist=true`, `ddl-auto=update`), or you can pre-initialize all 7 databases by running [`database/mysql-init.sql`](database/mysql-init.sql) in **MySQL Workbench**:
- `talent_auth_db` (`users`)
- `talent_candidate_db` (`candidates`)
- `talent_job_db` (`jobs`)
- `talent_application_db` (`job_applications`)
- `talent_pipeline_db` (`candidate_pipelines`, `pipeline_history`)
- `talent_interview_db` (`interviews`)
- `talent_notification_db` (`notifications`)

In **MySQL Workbench**, verify CRUD persistence after running API calls:
```sql
SHOW DATABASES LIKE 'talent_%';
SELECT * FROM talent_auth_db.users;
SELECT * FROM talent_candidate_db.candidates;
SELECT * FROM talent_job_db.jobs;
SELECT * FROM talent_application_db.job_applications;
SELECT * FROM talent_pipeline_db.candidate_pipelines;
SELECT * FROM talent_interview_db.interviews;
SELECT * FROM talent_notification_db.notifications;
```

> **Note:** Spring Boot reads `.env` via `spring.config.import: optional:file:.env[.properties],optional:file:../.env[.properties]`. Do **not** wrap values in quotes in `.env`.

---

## 4. How to Run the Platform

### Prerequisites:
- Java 21 JDK
- MySQL 8.0 Server & MySQL Workbench
- Node.js 18+ and npm
- Apache Maven 3.9+

### Step 1: Compile & Run Automated Tests
```powershell
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' test
```

### Step 2: Start Netflix Eureka Registry (Port 8761)
```powershell
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' spring-boot:run -f eureka-server/pom.xml
```
*Eureka Dashboard:* `http://localhost:8761`

### Step 3: Start Spring Cloud API Gateway (Port 8080)
```powershell
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' spring-boot:run -f api-gateway/pom.xml
```

### Step 4: Start Domain Microservices
Launch in separate terminals:
```powershell
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' spring-boot:run -f auth-service/pom.xml
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' spring-boot:run -f candidate-service/pom.xml
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' spring-boot:run -f job-service/pom.xml
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' spring-boot:run -f application-service/pom.xml
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' spring-boot:run -f pipeline-service/pom.xml
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' spring-boot:run -f interview-service/pom.xml
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' spring-boot:run -f notification-service/pom.xml
```

### Step 5: Launch Frontend Application (Port 5173)
```powershell
npm --prefix frontend run dev
```
*Platform URL:* `http://localhost:5173`

---

## 5. Complete REST API Reference (CRUD Coverage)

All endpoints are routed through `http://localhost:8080`. Full request/response contracts are documented in [`docs/API_DOCUMENTATION.md`](docs/API_DOCUMENTATION.md).

| Service | `GET` | `POST` | `PUT` / `PATCH` | `DELETE` |
| :--- | :--- | :--- | :--- | :--- |
| **Auth** | `/api/auth/validate`, `/api/auth/users`, `/api/auth/users/{id}`, `/api/auth/users/email/{email}` | `/api/auth/register`, `/api/auth/login` | `PUT /api/auth/users/{id}` | `DELETE /api/auth/users/{id}` |
| **Candidate** | `/api/candidates`, `/api/candidates/{id}`, `/api/candidates/email/{email}` | `/api/candidates` | `PUT /api/candidates/{id}`, `PATCH /api/candidates/{id}/status` | `DELETE /api/candidates/{id}` |
| **Job** | `/api/jobs`, `/api/jobs/{id}` | `/api/jobs` | `PUT /api/jobs/{id}`, `PATCH /api/jobs/{id}/status` | `DELETE /api/jobs/{id}` |
| **Application** | `/api/applications`, `/api/applications/{id}`, `/candidate/{id}`, `/job/{id}` | `/api/applications` | `PUT /api/applications/{id}`, `PATCH /{id}/status`, `PATCH /{id}/assign` | `DELETE /api/applications/{id}` |
| **Pipeline** | `/api/pipeline`, `/api/pipeline/{id}`, `/application/{appId}`, `/{id}/history`, `/kanban`, `/analytics` | `/api/pipeline`, `/api/pipeline/{id}/move` | `PUT /api/pipeline/{id}` | `DELETE /api/pipeline/{id}` |
| **Interview** | `/api/interviews`, `/api/interviews/{id}`, `/application/{id}`, `/candidate/{id}`, `/interviewer/{id}` | `/api/interviews` | `PUT /api/interviews/{id}`, `PUT /{id}/reschedule`, `PUT /{id}/feedback`, `PUT /{id}/cancel` | `DELETE /api/interviews/{id}` |
| **Notification** | `/api/notifications`, `/api/notifications/{id}` | `/api/notifications`, `/api/notifications/status`, `/api/notifications/email/otp` | `PUT /api/notifications/{id}`, `PUT /api/notifications/{id}/read` | `DELETE /api/notifications/{id}` |

---

## 6. Automated Testing, Load Balancing & Docker / AWS Deployment

### Full Maven Test Suite & Surefire Reports
Ensure MySQL 8.0 is running and `.env` is configured, then run:
```powershell
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' clean test -T 1C
```
- Verified suite across all 9 microservices: **70 tests run** (31 Unit + 39 Integration), **0 Failures, 0 Errors, 0 Skipped**.
- Surefire reports are generated under each module's `target/surefire-reports/`.

### Spring Cloud LoadBalancer Multi-Instance Verification
Build executable JARs cleanly (`repackage` enabled in root `pom.xml`):
```powershell
& 'C:\Users\gatti bhavana\.m2\wrapper\dists\apache-maven-3.9.6-bin\3311e1d4\apache-maven-3.9.6\bin\mvn.cmd' package -DskipTests -T 1C -pl eureka-server,auth-service,api-gateway,job-service
```
Launch two `JOB-SERVICE` instances (e.g. ports `8083` and `8093`), verify both appear `UP` in Eureka (`/eureka/apps`), and hit `GET http://localhost:8080/api/jobs/instance-info` repeatedly with a Bearer JWT to observe round-robin routing across both instances.

### Local Docker Compose (Full 11-Container Stack + Nginx Reverse Proxy)
All 9 microservices use multi-stage `maven:3.9.6-eclipse-temurin-21` -> `eclipse-temurin:21-jre-alpine` Dockerfiles, and `frontend/Dockerfile` builds Vite + Nginx (`frontend/nginx.conf` with SPA fallback and `/api/` proxy to `api-gateway:8080`):
```powershell
Copy-Item .env.example .env   # Fill in local DB_PASSWORD, JWT_SECRET, and optional MAIL_* credentials
docker compose config
docker compose up --build -d
docker compose ps
```
*Frontend URL:* `http://localhost:5173` | *API Gateway:* `http://localhost:8080` | *Eureka:* `http://localhost:8761`

### AWS Cloud & Terraform IaC Deployment
Modular Terraform files are provided in [`terraform/`](terraform/) for VPC, NAT Gateway, Security Groups, Amazon ECR (10 repositories), Amazon RDS MySQL 8.0 (`manage_master_user_password = true`), AWS Secrets Manager, CloudWatch Logs, ALB, Cloud Map Service Discovery, and ECS Fargate. See [`docs/DEPLOYMENT_AWS.md`](docs/DEPLOYMENT_AWS.md) for the full provisioning and rollout workflow.

---

## 7. Postman API Testing & Integration

The repository includes a Postman test suite in [`postman/`](postman):
- **Collection File:** [`postman/TalentFlow-API-Collection.json`](postman/TalentFlow-API-Collection.json)
- **Environment File:** [`postman/TalentFlow-Environment.json`](postman/TalentFlow-Environment.json)
- **Guide:** [`postman/README.md`](postman/README.md)

Run via Newman CLI:
```powershell
newman run "postman/TalentFlow-API-Collection.json" -e "postman/TalentFlow-Environment.json"
```

---

## 7. Team Coordination, Branch Management & GitHub Workflow

### Suggested Team Responsibility Matrix
| Team Member Role | Assigned Microservices / Modules | Primary Responsibilities |
| :--- | :--- | :--- |
| **Member 1 (Platform & Security Lead)** | `eureka-server`, `api-gateway`, `auth-service` | Eureka service registry, Gateway `lb://` routing, JWT generation/validation, RBAC, Spring Security |
| **Member 2 (Talent & Requisition Lead)** | `candidate-service`, `job-service` | Candidate & Job CRUD APIs, MySQL JPA schemas, search/filtering, validation |
| **Member 3 (Orchestration & Application Lead)** | `application-service`, `pipeline-service` | Inter-service validation, duplicate `409` checks, 7-stage Kanban state machine & audit history |
| **Member 4 (Evaluation, Notifications & UI Lead)** | `interview-service`, `notification-service`, `frontend` | Interview scheduling/scorecards, notification feeds, React UI integration, Postman & QA |

### Recommended Git Branching & Commit Workflow
1. Create a feature branch from `main` for each task:
   ```powershell
   git checkout -b feat/mysql-and-crud-completion
   ```
2. Stage and commit logical units with Conventional Commits:
   ```powershell
   git add eureka-server api-gateway auth-service
   git commit -m "feat(gateway,auth): enable lb:// Eureka routing, Gateway error handling, and RBAC user CRUD"

   git add candidate-service job-service application-service pipeline-service interview-service notification-service
   git commit -m "feat(services): configure MySQL 8.0 persistence, complete REST CRUD, validation, and tests"

   git add database docs README.md .env.example docker-compose.yml
   git commit -m "docs: add MySQL Workbench init script, API specs, and Review 1 setup guide"
   ```
3. Sync with `main` and resolve any merge conflicts before pushing:
   ```powershell
   git fetch origin
   git rebase origin/main
   git push -u origin feat/mysql-and-crud-completion
   ```
4. Open a Pull Request on GitHub for peer review and merge into `main`.
