# Secrets Manager containers (populate actual secret values via AWS CLI/Console after terraform apply; never store in Terraform code)
resource "aws_secretsmanager_secret" "jwt_secret" {
  name                    = "${local.name_prefix}/jwt-secret"
  description             = "JWT HS256 signing key (minimum 32 characters) for TalentFlow Auth Service & API Gateway"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret" "internal_service_key" {
  name                    = "${local.name_prefix}/internal-service-key"
  description             = "Internal microservice shared header key for TalentFlow inter-service calls"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret" "smtp_credentials" {
  name                    = "${local.name_prefix}/smtp-credentials"
  description             = "JSON secret holding MAIL_USERNAME, MAIL_PASSWORD, and MAIL_FROM for Notification Service"
  recovery_window_in_days = 0
}

resource "aws_cloudwatch_log_group" "ecs_services" {
  for_each          = toset(local.container_services)
  name              = "/ecs/${local.name_prefix}/${each.value}"
  retention_in_days = var.log_retention_days
}
