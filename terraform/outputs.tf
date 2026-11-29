output "alb_dns_name" {
  description = "Public Application Load Balancer DNS name"
  value       = aws_lb.main.dns_name
}

output "ecs_cluster_name" {
  description = "ECS Fargate cluster name"
  value       = aws_ecs_cluster.main.name
}

output "cloud_map_namespace" {
  description = "Private Cloud Map DNS namespace"
  value       = aws_service_discovery_private_dns_namespace.main.name
}

output "rds_endpoint" {
  description = "RDS MySQL 8.0 endpoint hostname"
  value       = aws_db_instance.mysql.address
}

output "rds_master_user_secret_arn" {
  description = "AWS-managed Secrets Manager ARN holding RDS MySQL master credentials"
  value       = aws_db_instance.mysql.master_user_secret[0].secret_arn
}

output "secrets_manager_arns" {
  description = "Secrets Manager ARNs that must be populated before ECS service rollout"
  value = {
    jwt_secret           = aws_secretsmanager_secret.jwt_secret.arn
    internal_service_key = aws_secretsmanager_secret.internal_service_key.arn
    smtp_credentials     = aws_secretsmanager_secret.smtp_credentials.arn
  }
}

output "ecr_repository_urls" {
  description = "Amazon ECR repository URLs for all TalentFlow container images"
  value       = { for k, repo in aws_ecr_repository.services : k => repo.repository_url }
}
