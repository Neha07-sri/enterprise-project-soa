-- ============================================================================
-- TalentFlow - Enterprise Talent Acquisition & Pipeline Orchestration Engine
-- MySQL 8.0 Database Initialization & Verification Script (MySQL Workbench)
-- ============================================================================
-- Note: Each microservice connects to its own isolated database schema
-- (Database-per-Service pattern) with `createDatabaseIfNotExist=true` and
-- Hibernate `ddl-auto=update`. Run this script in MySQL Workbench if you want
-- to pre-create the schemas before booting the services.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS talent_auth_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS talent_candidate_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS talent_job_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS talent_application_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS talent_pipeline_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS talent_interview_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS talent_notification_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- Verify all microservice databases exist
SHOW DATABASES LIKE 'talent_%';

-- ============================================================================
-- Post-Startup Verification Queries (Run after starting services / Postman)
-- ============================================================================
-- SELECT id, name, email, role, department, created_at FROM talent_auth_db.users;
-- SELECT id, full_name, email, title, status, created_at FROM talent_candidate_db.candidates;
-- SELECT id, title, department, location, status, created_at FROM talent_job_db.jobs;
-- SELECT id, candidate_id, job_id, status, applied_date FROM talent_application_db.job_applications;
-- SELECT id, application_id, candidate_id, job_id, current_stage, updated_at FROM talent_pipeline_db.candidate_pipelines;
-- SELECT id, pipeline_id, from_stage, to_stage, moved_by_name, timestamp FROM talent_pipeline_db.pipeline_history;
-- SELECT id, application_id, candidate_id, interviewer_id, interview_type, status, rating FROM talent_interview_db.interviews;
-- SELECT id, recipient_email, title, type, is_read, created_at FROM talent_notification_db.notifications;
