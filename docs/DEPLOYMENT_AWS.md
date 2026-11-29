# TalentFlow — AWS Deployment & Terraform Operations Guide

> [!CAUTION]
> Provisioning the AWS resources in [`terraform/`](../terraform) incurs AWS charges (NAT Gateway, Application Load Balancer, RDS MySQL, and 10 ECS Fargate tasks). Do **not** run `terraform apply` unless you intend to create live paid AWS resources.

---

## 1. Target AWS Architecture

1. **Networking (`vpc.tf`)**:
   - VPC (`10.20.0.0/16`) across 2 Availability Zones with 2 Public Subnets (ALB + NAT Gateway) and 2 Private Subnets (ECS Fargate tasks + RDS MySQL).
   - Security Groups enforcing least-privilege ingress: ALB (`80/443`) -> ECS Tasks (`80`, `8080-8087`, `8761`) -> RDS MySQL (`3306` from ECS SG only).
2. **Database (`rds.tf`)**:
   - Private Amazon RDS MySQL 8.0 (`storage_encrypted = true`) with `manage_master_user_password = true` so AWS generates and rotates the master password in AWS Secrets Manager cleanly.
3. **Secrets & Observability (`secrets.tf`, `iam.tf`)**:
   - AWS Secrets Manager containers for `jwt-secret`, `internal-service-key`, and `smtp-credentials` (`MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`).
   - Per-service CloudWatch Log Groups (`/ecs/<project>-<env>/<service>`).
4. **Containers, Discovery & Ingress (`ecr.tf`, `ecs.tf`, `alb.tf`)**:
   - 10 Amazon ECR repositories (`scan_on_push = true`).
   - ECS Fargate cluster + AWS Cloud Map private DNS namespace (`talentflow-prod.local`) + Netflix Eureka (`eureka-server:8761`).
   - Public Application Load Balancer forwarding `/api/*` and `/actuator/*` to `api-gateway:8080`, and `/*` to `frontend:80` (Nginx).

---

## 2. Step-by-Step AWS Deployment Workflow (Operator-Controlled)

### Step 1: Initialize & Preview Terraform Plan
```powershell
cd terraform
Copy-Item terraform.tfvars.example terraform.tfvars
terraform init
terraform fmt -check
terraform validate
terraform plan -out=tfplan
```

### Step 2: Provision Core Infrastructure & Populate Secrets (Only When Approved)
```powershell
terraform apply tfplan
```
After creation, populate the Secrets Manager placeholders (never commit these values to Git):
```bash
aws secretsmanager put-secret-value \
  --secret-id talentflow-prod/jwt-secret \
  --secret-string "<STRONG_32+_CHAR_JWT_SECRET>"

aws secretsmanager put-secret-value \
  --secret-id talentflow-prod/internal-service-key \
  --secret-string "<STRONG_INTERNAL_SERVICE_KEY>"

aws secretsmanager put-secret-value \
  --secret-id talentflow-prod/smtp-credentials \
  --secret-string '{"MAIL_USERNAME":"your-gmail@gmail.com","MAIL_PASSWORD":"your-16-char-app-password","MAIL_FROM":"your-gmail@gmail.com"}'
```

### Step 3: Initialize MySQL Schemas on RDS
Connect from an authorized bastion or ECS one-off task using the RDS endpoint (`terraform output rds_endpoint`) and execute [`database/mysql-init.sql`](../database/mysql-init.sql) to pre-create all 7 schemas (`talent_auth_db` through `talent_notification_db`).

### Step 4: Build & Push Images to Amazon ECR
Authenticate Docker to ECR, then build each image from the repository root (`context: .`):
```bash
AWS_ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
AWS_REGION=ap-south-1
REGISTRY="${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com/talentflow-prod"

aws ecr get-login-password --region "${AWS_REGION}" | docker login --username AWS --password-stdin "${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com"

for svc in eureka-server api-gateway auth-service candidate-service job-service application-service pipeline-service interview-service notification-service frontend; do
  docker build -f "${svc}/Dockerfile" -t "${REGISTRY}/${svc}:1.0.0" .
  docker push "${REGISTRY}/${svc}:1.0.0"
done
```

### Step 5: Roll Out ECS Services & Verify
```bash
aws ecs list-services --cluster talentflow-prod-cluster
curl -i "http://$(terraform -chdir=terraform output -raw alb_dns_name)/actuator/health"
```
