variable "enable_elasticache" {
  description = "Enable AWS ElastiCache for Redis (recommended for production)"
  type        = bool
  default     = false
}

variable "redis_node_type" {
  description = "ElastiCache node type"
  type        = string
  default     = "cache.t3.micro"
}

variable "redis_num_cache_nodes" {
  description = "Number of cache nodes for ElastiCache"
  type        = number
  default     = 1
}

