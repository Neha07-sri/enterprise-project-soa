variable "project_name" {
  description = "Base project prefix used across AWS resource names"
  type        = string
  default     = "talentflow"
}

variable "environment" {
  description = "Deployment environment name (e.g., dev, staging, prod)"
  type        = string
  default     = "prod"
}

variable "aws_region" {
  description = "AWS region to deploy infrastructure into"
  type        = string
  default     = "ap-south-1"
}

variable "vpc_cidr" {
  description = "CIDR block for the TalentFlow VPC"
  type        = string
  default     = "10.20.0.0/16"
}

variable "public_subnet_cidrs" {
  description = "Public subnet CIDR blocks for ALB and NAT Gateway"
  type        = list(string)
  default     = ["10.20.1.0/24", "10.20.2.0/24"]
}

variable "private_subnet_cidrs" {
  description = "Private subnet CIDR blocks for ECS Fargate tasks and RDS MySQL"
  type        = list(string)
  default     = ["10.20.11.0/24", "10.20.12.0/24"]
}

variable "db_instance_class" {
  description = "Amazon RDS MySQL instance size"
  type        = string
  default     = "db.t3.micro"
}

variable "db_allocated_storage" {
  description = "RDS storage size in GB"
  type        = number
  default     = 20
}

variable "db_username" {
  description = "Master username for RDS MySQL (password managed automatically in AWS Secrets Manager)"
  type        = string
  default     = "talentadmin"
}

variable "db_skip_final_snapshot" {
  description = "Whether to skip final snapshot on RDS destroy (set false for production)"
  type        = bool
  default     = true
}

variable "image_tag" {
  description = "Docker image tag pushed to Amazon ECR for all services"
  type        = string
  default     = "latest"
}

variable "service_cpu" {
  description = "Fargate CPU units per Spring Boot service task (256, 512, 1024, etc.)"
  type        = number
  default     = 512
}

variable "service_memory" {
  description = "Fargate memory (MiB) per Spring Boot service task"
  type        = number
  default     = 1024
}

variable "cors_allowed_origins" {
  description = "Allowed CORS origins for API Gateway"
  type        = string
  default     = "https://talentflow.example.com"
}

variable "smtp_host" {
  description = "SMTP host for Notification Service transactional emails"
  type        = string
  default     = "smtp.gmail.com"
}

variable "smtp_port" {
  description = "SMTP port for Notification Service transactional emails"
  type        = number
  default     = 587
}

variable "log_retention_days" {
  description = "CloudWatch Logs retention period in days"
  type        = number
  default     = 14
}
