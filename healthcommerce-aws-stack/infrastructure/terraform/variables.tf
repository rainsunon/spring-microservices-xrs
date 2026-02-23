variable "aws_region" {
  description = "AWS region to deploy to"
  type        = string
  default     = "us-east-1"
}

variable "cluster_name" {
  description = "EKS cluster name"
  type        = string
  default     = "healthcommerce-eks"
}

variable "eks_version" {
  description = "EKS Kubernetes version"
  type        = string
  default     = "1.29"
}

variable "vpc_cidr" {
  description = "CIDR block for the VPC"
  type        = string
  default     = "10.0.0.0/16"
}

variable "availability_zones" {
  description = "List of availability zones to use. Leave empty to auto-select"
  type        = list(string)
  default     = []
}

variable "node_instance_types" {
  description = "Instance types for managed node group"
  type        = list(string)
  default     = ["t3.medium"]
}

variable "node_min_size" {
  description = "Minimum nodes for managed node group"
  type        = number
  default     = 2
}

variable "node_max_size" {
  description = "Maximum nodes for managed node group"
  type        = number
  default     = 5
}

variable "node_desired_size" {
  description = "Desired nodes for managed node group"
  type        = number
  default     = 3
}

variable "fargate_namespaces" {
  description = "Namespaces scheduled on Fargate"
  type        = list(string)
  default     = ["fargate"]
}

variable "tags" {
  description = "Tags to apply to AWS resources"
  type        = map(string)
  default     = {
    Project = "healthcommerce"
  }
}

variable "ecr_image_retention_count" {
  description = "Number of images to retain per ECR repository"
  type        = number
  default     = 30
}

variable "image_tag" {
  description = "Image tag to deploy via Helm"
  type        = string
  default     = "latest"
}

variable "image_tags" {
  description = "Optional per-service image tags; overrides image_tag when provided"
  type        = map(string)
  default     = {}
}

variable "image_pull_secrets" {
  description = "List of image pull secrets to attach to pods"
  type = list(object({
    name = string
  }))
  default = []
}
