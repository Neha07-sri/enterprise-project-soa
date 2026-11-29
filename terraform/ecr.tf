locals {
  container_services = [
    "eureka-server",
    "api-gateway",
    "auth-service",
    "candidate-service",
    "job-service",
    "application-service",
    "pipeline-service",
    "interview-service",
    "notification-service",
    "frontend"
  ]
}

resource "aws_ecr_repository" "services" {
  for_each             = toset(local.container_services)
  name                 = "${var.project_name}-${var.environment}/${each.value}"
  image_tag_mutability = "MUTABLE"
  force_delete         = true

  image_scanning_configuration {
    scan_on_push = true
  }
}

resource "aws_ecr_lifecycle_policy" "keep_recent" {
  for_each   = aws_ecr_repository.services
  repository = each.value.name

  policy = jsonencode({
    rules = [
      {
        rulePriority = 1
        description  = "Retain last 10 container images"
        selection = {
          tagStatus   = "any"
          countType   = "imageCountMoreThan"
          countNumber = 10
        }
        action = {
          type = "expire"
        }
      }
    ]
  })
}
