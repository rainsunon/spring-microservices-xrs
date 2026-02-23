terraform {
  required_version = ">= 1.7.0"
}

provider "aws" {
  region = var.region
}

module "s3" {
  source      = "../../infra/s3"
  name        = var.name
  region      = var.region
  bucket_name = var.bucket_name
}

module "sqs" {
  source = "../../infra/sqs"
  name   = "${var.name}-reporting-jobs"
  region = var.region
}

module "iam" {
  source        = "../../infra/iam"
  name          = var.name
  region        = var.region
  s3_bucket_arn = module.s3.bucket_arn
  kms_key_arn   = module.s3.kms_key_arn
  sqs_queue_arn = module.sqs.queue_arn
  s3_prefix     = "reports"
}

# Optional CloudFront
module "cloudfront" {
  source          = "../../infra/cloudfront"
  name            = var.name
  region          = var.region
  enabled         = false
  s3_bucket_name  = module.s3.bucket_name
  s3_prefix       = "reports"
}

output "bucket"      { value = module.s3.bucket_name }
output "queue_url"   { value = module.sqs.queue_url }
output "api_role"    { value = module.iam.api_role_arn }
output "worker_role" { value = module.iam.worker_role_arn }
