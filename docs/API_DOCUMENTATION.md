# OpenAPI / Swagger REST API Specification

All microservice APIs are exposed through the Spring Cloud API Gateway entry point at `http://localhost:8080`, which resolves service instances dynamically via Netflix Eureka (`lb://SERVICE-NAME`).

---

## 1. Authentication Service (`/api/auth/**`)

| Endpoint | Method | Security | Request Body / Parameters | Response Status | Description |
| :--- | :---: | :---: | :--- | :---: | :--- |
| `/api/auth/login` | `POST` | Public | `{ email, password }` | 200 OK / 401 | Authenticate credentials and return signed JWT Bearer token |
| `/api/auth/register` | `POST` | Public | `{ name, email, password, role, department }` | 201 Created / 400 / 409 | Register new system user with BCrypt password hashing |
| `/api/auth/validate` | `GET` | Public | `?token=...` | 200 OK | Validate active JWT token signature and expiry |
| `/api/auth/users` | `GET` | Bearer JWT (`ADMIN`, `HR_MANAGER`) | None | 200 OK / 401 / 403 | List all registered system users (RBAC governance) |
| `/api/auth/users/{id}` | `GET` | Bearer JWT (`ADMIN`, `HR_MANAGER`) | None | 200 OK / 404 | Get user details by user ID |
| `/api/auth/users/email/{email}` | `GET` | Bearer JWT (`ADMIN`, `HR_MANAGER`) | None | 200 OK / 404 | Get user details by email address |
| `/api/auth/users/{id}` | `PUT` | Bearer JWT (`ADMIN`, `HR_MANAGER`) | `{ name, role, department, password? }` | 200 OK / 400 / 404 | Update system user details or role |
| `/api/auth/users/{id}` | `DELETE` | Bearer JWT (`ADMIN`, `HR_MANAGER`) | None | 204 No Content / 404 | Delete system user record |

---

## 2. Candidate Service (`/api/candidates/**`)

| Endpoint | Method | Security | Request Body / Parameters | Response Status | Description |
| :--- | :---: | :---: | :--- | :---: | :--- |
| `/api/candidates` | `POST` | Bearer JWT | Candidate profile JSON (`@Valid`) | 201 Created / 400 | Create or resolve candidate dossier record |
| `/api/candidates` | `GET` | Bearer JWT | `?query=...&skills=...&status=...` | 200 OK | Search, filter by skills/status, and list candidate profiles |
| `/api/candidates/{id}` | `GET` | Bearer JWT | None | 200 OK / 400 / 404 | Retrieve candidate dossier by ID |
| `/api/candidates/email/{email}` | `GET` | Bearer JWT | None | 200 OK / 400 / 404 | Retrieve candidate dossier by email |
| `/api/candidates/{id}` | `PUT` | Bearer JWT | Updated candidate JSON (`@Valid`) | 200 OK / 400 / 404 | Update candidate profile details & resume |
| `/api/candidates/{id}/status` | `PATCH` | Bearer JWT | `{ status }` | 200 OK / 400 / 404 | Update candidate operational status |
| `/api/candidates/{id}` | `DELETE` | Bearer JWT | None | 204 No Content / 404 | Delete candidate record |

---

## 3. Job Requisition Service (`/api/jobs/**`)

| Endpoint | Method | Security | Request Body / Parameters | Response Status | Description |
| :--- | :---: | :---: | :--- | :---: | :--- |
| `/api/jobs` | `POST` | Bearer JWT | Job requisition JSON (`@Valid`) | 201 Created / 400 | Create and publish job requisition |
| `/api/jobs` | `GET` | Bearer JWT | `?search=...&department=...&status=...` | 200 OK | Search and filter job requisitions |
| `/api/jobs/{id}` | `GET` | Bearer JWT | None | 200 OK / 400 / 404 | Get detailed requisition specifications |
| `/api/jobs/{id}` | `PUT` | Bearer JWT | Updated job JSON (`@Valid`) | 200 OK / 400 / 404 | Update requisition specifications |
| `/api/jobs/{id}/status` | `PATCH` | Bearer JWT | `{ status }` | 200 OK / 400 / 404 | Change requisition status (`OPEN`, `CLOSED`, `ON_HOLD`) |
| `/api/jobs/{id}` | `DELETE` | Bearer JWT | None | 204 No Content / 404 | Remove job requisition |

---

## 4. Application Service (`/api/applications/**`)

| Endpoint | Method | Security | Request Body / Parameters | Response Status | Description |
| :--- | :---: | :---: | :--- | :---: | :--- |
| `/api/applications` | `POST` | Bearer JWT | `{ candidateId, jobId, coverLetter, ... }` | 201 / 400 / 404 / 409 / 503 | Submit job application (validates candidate & job via Eureka, checks duplicates) |
| `/api/applications` | `GET` | Bearer JWT | `?status=...` | 200 OK | Retrieve all job applications |
| `/api/applications/{id}` | `GET` | Bearer JWT | None | 200 OK / 400 / 404 | Get application details by ID |
| `/api/applications/candidate/{candidateId}` | `GET` | Bearer JWT | None | 200 OK / 400 | Get all applications submitted by candidate |
| `/api/applications/job/{jobId}` | `GET` | Bearer JWT | None | 200 OK / 400 | Get all applications for a specific job requisition |
| `/api/applications/{id}` | `PUT` | Bearer JWT | Updated application JSON | 200 OK / 404 | Update application record |
| `/api/applications/{id}/status` | `PATCH` | Bearer JWT | `{ status }` | 200 OK / 400 / 404 | Synchronize application stage status |
| `/api/applications/{id}/assign` | `PATCH` | Bearer JWT | `{ recruiterId, recruiterName }` | 200 OK / 400 / 404 | Assign recruiter to application |
| `/api/applications/{id}` | `DELETE` | Bearer JWT | None | 204 No Content / 404 | Delete job application record |

---

## 5. Recruitment Pipeline Service (`/api/pipeline/**`)

| Endpoint | Method | Security | Request Body / Parameters | Response Status | Description |
| :--- | :---: | :---: | :--- | :---: | :--- |
| `/api/pipeline` | `POST` | Bearer JWT | Pipeline initialization JSON (`@Valid`) | 201 Created / 400 | Initialize pipeline entry at stage `APPLIED` |
| `/api/pipeline` | `GET` | Bearer JWT | `?jobId=...` | 200 OK | List all active pipeline entries |
| `/api/pipeline/{id}` | `GET` | Bearer JWT | None | 200 OK / 400 / 404 | Get pipeline record by ID |
| `/api/pipeline/application/{applicationId}` | `GET` | Bearer JWT | None | 200 OK / 400 / 404 | Lookup pipeline entry by application ID |
| `/api/pipeline/{id}` | `PUT` | Bearer JWT | Updated pipeline JSON | 200 OK / 404 | Update pipeline record details |
| `/api/pipeline/{id}/move` | `POST` | Bearer JWT | `{ toStage, forceMove, comments, movedByName }` | 200 OK / 400 / 404 | Execute stage transition with validation & audit log |
| `/api/pipeline/{id}/history` | `GET` | Bearer JWT | None | 200 OK / 404 | Retrieve immutable stage transition audit history |
| `/api/pipeline/kanban` | `GET` | Bearer JWT | `?jobId=...` | 200 OK | Retrieve candidates grouped by pipeline stages |
| `/api/pipeline/analytics` | `GET` | Bearer JWT | None | 200 OK | Get conversion and stage distribution metrics |
| `/api/pipeline/{id}` | `DELETE` | Bearer JWT | None | 204 No Content / 404 | Delete pipeline entry and its stage history |

---

## 6. Interview Evaluation Service (`/api/interviews/**`)

| Endpoint | Method | Security | Request Body / Parameters | Response Status | Description |
| :--- | :---: | :---: | :--- | :---: | :--- |
| `/api/interviews` | `POST` | Bearer JWT | Session schedule JSON (`@Valid`) | 201 Created / 400 | Schedule interview session |
| `/api/interviews` | `GET` | Bearer JWT | None | 200 OK | List scheduled interview sessions |
| `/api/interviews/{id}` | `GET` | Bearer JWT | None | 200 OK / 400 / 404 | Get interview details by ID |
| `/api/interviews/application/{applicationId}` | `GET` | Bearer JWT | None | 200 OK / 400 | Get interviews by application ID |
| `/api/interviews/candidate/{candidateId}` | `GET` | Bearer JWT | None | 200 OK / 400 | Get interviews by candidate ID |
| `/api/interviews/interviewer/{interviewerId}` | `GET` | Bearer JWT | None | 200 OK / 400 | Get interviews assigned to interviewer |
| `/api/interviews/{id}` | `PUT` | Bearer JWT | Updated interview JSON (`@Valid`) | 200 OK / 400 / 404 | Update interview schedule or meeting link |
| `/api/interviews/{id}/feedback` | `PUT` | Bearer JWT | Scorecard evaluation payload (`rating` 1-5) | 200 OK / 400 / 404 | Record competency ratings & recommendation |
| `/api/interviews/{id}/cancel` | `PUT` | Bearer JWT | `{ reason }` (optional) | 200 OK / 404 | Cancel interview session |
| `/api/interviews/{id}` | `DELETE` | Bearer JWT | None | 204 No Content / 404 | Delete interview record |

---

## 7. Notification Service (`/api/notifications/**`)

| Endpoint | Method | Security | Request Body / Parameters | Response Status | Description |
| :--- | :---: | :---: | :--- | :---: | :--- |
| `/api/notifications` | `POST` | Bearer JWT | `{ recipientId, recipientEmail, title, message, type }` | 201 Created / 400 | Create and dispatch notification |
| `/api/notifications` | `GET` | Bearer JWT | `?userId=...&email=...` | 200 OK | Retrieve notification feed (optionally filtered by user/email) |
| `/api/notifications/{id}` | `GET` | Bearer JWT | None | 200 OK / 400 / 404 | Retrieve notification by ID |
| `/api/notifications/{id}` | `PUT` | Bearer JWT | Updated notification JSON (`@Valid`) | 200 OK / 400 / 404 | Update notification record |
| `/api/notifications/{id}/read` | `PUT` | Bearer JWT | None | 200 OK / 404 | Mark specific notification as read |
| `/api/notifications/{id}` | `DELETE` | Bearer JWT | None | 204 No Content / 404 | Delete notification record |
