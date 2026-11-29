resource "aws_ecs_cluster" "main" {
  name = "${local.name_prefix}-cluster"

  setting {
    name  = "containerInsights"
    value = "enabled"
  }
}

resource "aws_service_discovery_private_dns_namespace" "main" {
  name        = "${local.name_prefix}.local"
  description = "Private Cloud Map DNS namespace for TalentFlow microservices"
  vpc         = aws_vpc.main.id
}

locals {
  eureka_default_zone = "http://eureka-server.${aws_service_discovery_private_dns_namespace.main.name}:8761/eureka/"

  backend_service_ports = {
    eureka-server        = 8761
    api-gateway          = 8080
    auth-service         = 8081
    candidate-service    = 8082
    job-service          = 8083
    application-service  = 8084
    pipeline-service     = 8085
    interview-service    = 8086
    notification-service = 8087
  }

  all_service_ports = merge(local.backend_service_ports, { frontend = 80 })

  db_services = toset([
    "auth-service",
    "candidate-service",
    "job-service",
    "application-service",
    "pipeline-service",
    "interview-service",
    "notification-service"
  ])

  jwt_services       = toset(["api-gateway", "auth-service", "notification-service"])
  internal_services  = toset(["auth-service", "application-service", "pipeline-service", "interview-service", "notification-service"])
  mail_services      = toset(["notification-service"])
}

resource "aws_service_discovery_service" "services" {
  for_each = local.all_service_ports
  name     = each.key

  dns_config {
    namespace_id = aws_service_discovery_private_dns_namespace.main.id

    dns_records {
      ttl  = 10
      type = "A"
    }

    routing_policy = "MULTIVALUE"
  }

  health_check_custom_config {
    failure_threshold = 1
  }
}

resource "aws_ecs_task_definition" "services" {
  for_each                 = local.all_service_ports
  family                   = "${local.name_prefix}-${each.key}"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = each.key == "frontend" ? 256 : var.service_cpu
  memory                   = each.key == "frontend" ? 512 : var.service_memory
  execution_role_arn       = aws_iam_role.ecs_task_execution.arn
  task_role_arn            = aws_iam_role.ecs_task_role.arn

  container_definitions = jsonencode([
    {
      name      = each.key
      image     = "${aws_ecr_repository.services[each.key].repository_url}:${var.image_tag}"
      essential = true

      portMappings = [
        {
          containerPort = each.value
          hostPort      = each.value
          protocol      = "tcp"
        }
      ]

      environment = concat(
        each.key == "eureka-server" ? [
          { name = "EUREKA_INSTANCE_HOSTNAME", value = "eureka-server.${aws_service_discovery_private_dns_namespace.main.name}" },
          { name = "EUREKA_CLIENT_REGISTER_WITH_EUREKA", value = "false" },
          { name = "EUREKA_CLIENT_FETCH_REGISTRY", value = "false" }
        ] : [],
        each.key != "eureka-server" && each.key != "frontend" ? [
          { name = "EUREKA_CLIENT_SERVICEURL_DEFAULTZONE", value = local.eureka_default_zone },
          { name = "EUREKA_INSTANCE_HOSTNAME", value = "${each.key}.${aws_service_discovery_private_dns_namespace.main.name}" },
          { name = "EUREKA_INSTANCE_PREFER_IP_ADDRESS", value = "true" }
        ] : [],
        contains(local.db_services, each.key) ? [
          { name = "DB_HOST", value = aws_db_instance.mysql.address },
          { name = "DB_PORT", value = "3306" },
          { name = "DB_USERNAME", value = var.db_username }
        ] : [],
        each.key == "api-gateway" ? [
          { name = "CORS_ALLOWED_ORIGINS", value = var.cors_allowed_origins }
        ] : [],
        contains(local.mail_services, each.key) ? [
          { name = "MAIL_HOST", value = var.smtp_host },
          { name = "MAIL_PORT", value = tostring(var.smtp_port) },
          { name = "MAIL_SMTP_AUTH", value = "true" },
          { name = "MAIL_STARTTLS", value = "true" }
        ] : []
      )

      secrets = concat(
        contains(local.db_services, each.key) ? [
          {
            name      = "DB_PASSWORD"
            valueFrom = "${aws_db_instance.mysql.master_user_secret[0].secret_arn}:password::"
          }
        ] : [],
        contains(local.jwt_services, each.key) ? [
          {
            name      = "JWT_SECRET"
            valueFrom = aws_secretsmanager_secret.jwt_secret.arn
          }
        ] : [],
        contains(local.internal_services, each.key) ? [
          {
            name      = "INTERNAL_SERVICE_SECRET"
            valueFrom = aws_secretsmanager_secret.internal_service_key.arn
          }
        ] : [],
        contains(local.mail_services, each.key) ? [
          {
            name      = "MAIL_USERNAME"
            valueFrom = "${aws_secretsmanager_secret.smtp_credentials.arn}:MAIL_USERNAME::"
          },
          {
            name      = "MAIL_PASSWORD"
            valueFrom = "${aws_secretsmanager_secret.smtp_credentials.arn}:MAIL_PASSWORD::"
          },
          {
            name      = "MAIL_FROM"
            valueFrom = "${aws_secretsmanager_secret.smtp_credentials.arn}:MAIL_FROM::"
          }
        ] : []
      )

      logConfiguration = {
        logDriver = "awslogs"
        options = {
          "awslogs-group"         = aws_cloudwatch_log_group.ecs_services[each.key].name
          "awslogs-region"        = var.aws_region
          "awslogs-stream-prefix" = "ecs"
        }
      }
    }
  ])
}

resource "aws_ecs_service" "services" {
  for_each        = local.all_service_ports
  name            = "${local.name_prefix}-${each.key}"
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.services[each.key].arn
  desired_count   = 1
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = aws_subnet.private[*].id
    security_groups  = [aws_security_group.ecs_tasks.id]
    assign_public_ip = false
  }

  service_registries {
    registry_arn = aws_service_discovery_service.services[each.key].arn
  }

  dynamic "load_balancer" {
    for_each = each.key == "frontend" ? [aws_lb_target_group.frontend.arn] : (each.key == "api-gateway" ? [aws_lb_target_group.api_gateway.arn] : [])
    content {
      target_group_arn = load_balancer.value
      container_name   = each.key
      container_port   = each.value
    }
  }

  depends_on = [aws_lb_listener.http]
}
