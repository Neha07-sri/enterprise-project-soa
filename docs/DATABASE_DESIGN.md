# Database Schema Design (MySQL 8.0)

The TalentFlow microservice platform strictly enforces database isolation per microservice domain (**Database-per-Service** pattern). Each service connects to its dedicated MySQL 8.0 database (`talent_<service>_db`) via Spring Data JPA and Hibernate (`ddl-auto=update`), with an `h2` Spring profile preserved for lightweight local development and automated testing.

---

## Service-to-Database Mapping

| Microservice | Port | MySQL Database Name | Primary Tables |
| :--- | :---: | :--- | :--- |
| `auth-service` | `8081` | `talent_auth_db` | `users` |
| `candidate-service` | `8082` | `talent_candidate_db` | `candidates` |
| `job-service` | `8083` | `talent_job_db` | `jobs` |
| `application-service` | `8084` | `talent_application_db` | `job_applications` |
| `pipeline-service` | `8085` | `talent_pipeline_db` | `candidate_pipelines`, `pipeline_history` |
| `interview-service` | `8086` | `talent_interview_db` | `interviews` |
| `notification-service` | `8087` | `talent_notification_db` | `notifications` |

Initialization and verification queries for MySQL Workbench are provided in [`database/mysql-init.sql`](../database/mysql-init.sql).

---

## 1. `auth-service` (`talent_auth_db.users`)

- `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
- `name` (`VARCHAR(255) NOT NULL`)
- `email` (`VARCHAR(255) NOT NULL UNIQUE`)
- `password` (`VARCHAR(255) NOT NULL`, BCrypt hashed)
- `role` (`VARCHAR(50) NOT NULL`: `ADMIN`, `HR_MANAGER`, `RECRUITER`, `INTERVIEWER`, `CANDIDATE`)
- `department` (`VARCHAR(255)`)
- `created_at` (`DATETIME`)

## 2. `candidate-service` (`talent_candidate_db.candidates`)

- `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
- `full_name` (`VARCHAR(255) NOT NULL`)
- `email` (`VARCHAR(255) NOT NULL UNIQUE`)
- `phone`, `location`, `title`, `skills` (`VARCHAR(1000)`), `experience_years`, `education`, `resume_url`, `summary` (`VARCHAR(2000)`), `status`, `created_at`, `updated_at`

## 3. `job-service` (`talent_job_db.jobs`)

- `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
- `title` (`VARCHAR(255) NOT NULL`), `department` (`VARCHAR(255) NOT NULL`)
- `required_skills`, `experience_level`, `location`, `employment_type`, `salary_range`, `description` (`VARCHAR(2000)`), `requirements` (`VARCHAR(2000)`), `status`, `created_by_id`, `created_at`, `updated_at`

## 4. `application-service` (`talent_application_db.job_applications`)

- `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
- `candidate_id` (`BIGINT NOT NULL`), `candidate_name`, `candidate_email`
- `job_id` (`BIGINT NOT NULL`), `job_title`, `department`
- `applied_date`, `status`, `recruiter_id`, `recruiter_name`, `cover_letter` (`VARCHAR(2000)`), `match_score`, `created_at`
- Unique constraint `uq_candidate_job (candidate_id, job_id)` prevents duplicate submissions (`409 Conflict`).

## 5. `pipeline-service` (`talent_pipeline_db`)

- **`candidate_pipelines`**: `id`, `application_id` (`UNIQUE NOT NULL`), `candidate_id`, `candidate_name`, `candidate_email`, `skills`, `experience_years`, `job_id`, `job_title`, `current_stage`, `assigned_recruiter_id`, `assigned_recruiter_name`, `created_at`, `updated_at`
- **`pipeline_history`**: `id`, `pipeline_id` (`NOT NULL`), `from_stage`, `to_stage` (`NOT NULL`), `moved_by_user_id`, `moved_by_name`, `comments` (`VARCHAR(2000)`), `timestamp`

## 6. `interview-service` (`talent_interview_db.interviews`)

- `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
- `application_id` (`NOT NULL`), `candidate_id`, `candidate_name`, `job_id`, `job_title`, `interviewer_id`, `interviewer_name`, `scheduled_time`, `duration_minutes`, `interview_type`, `meeting_link`, `status`, `feedback` (`VARCHAR(2000)`), `rating` (`1-5`), `created_at`, `updated_at`

## 7. `notification-service` (`talent_notification_db.notifications`)

- `id` (`BIGINT AUTO_INCREMENT PRIMARY KEY`)
- `recipient_id`, `recipient_email`, `title` (`NOT NULL`), `message` (`VARCHAR(2000) NOT NULL`), `type`, `is_read`, `created_at`
