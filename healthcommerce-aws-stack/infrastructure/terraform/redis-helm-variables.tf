variable "redis_endpoint" {
  description = "Redis endpoint (ElastiCache or in-cluster Redis)"
  type        = string
  default     = "redis"
}

variable "redis_port" {
  description = "Redis port"
  type        = number
  default     = 6379
}

