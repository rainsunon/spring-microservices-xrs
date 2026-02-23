variable "name"   { type = string }
variable "region" { type = string }

variable "sqs_queue_arn" { type = string }
variable "s3_bucket_arn" { type = string }
variable "kms_key_arn"   { type = string }

# S3 path scoping for least privilege, e.g., "reports"
variable "s3_prefix" { type = string default = "reports" }
