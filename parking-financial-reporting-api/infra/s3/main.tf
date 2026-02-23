terraform {
  required_version = ">= 1.7.0"
  required_providers {
    aws = { source = "hashicorp/aws", version = "~> 5.60" }
  }
}

provider "aws" {
  region = var.region
}

locals {
  bucket_name = var.bucket_name
  kms_alias   = "alias/${var.name}-s3-kms"
}

# KMS key for S3 SSE-KMS encryption (owner-managed)
resource "aws_kms_key" "s3" {
  description             = "KMS for ${var.name} S3 at-rest encryption"
  deletion_window_in_days = 7
  enable_key_rotation     = true
}

resource "aws_kms_alias" "s3" {
  name          = local.kms_alias
  target_key_id = aws_kms_key.s3.key_id
}

# S3 bucket
resource "aws_s3_bucket" "reports" {
  bucket = local.bucket_name
  force_destroy = false
}

# Block any public ACLs/policies
resource "aws_s3_bucket_public_access_block" "reports" {
  bucket                  = aws_s3_bucket.reports.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

# Versioning + server-side encryption
resource "aws_s3_bucket_versioning" "reports" {
  bucket = aws_s3_bucket.reports.id
  versioning_configuration { status = "Enabled" }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "reports" {
  bucket = aws_s3_bucket.reports.id
  rule {
    apply_server_side_encryption_by_default {
      kms_master_key_id = aws_kms_key.s3.arn
      sse_algorithm     = "aws:kms"
    }
    bucket_key_enabled = true
  }
}

# Lifecycle: IA at day 31, Glacier at day 90 (adjust per policy), optional expiry
resource "aws_s3_bucket_lifecycle_configuration" "reports" {
  bucket = aws_s3_bucket.reports.id
  rule {
    id     = "tiering"
    status = "Enabled"
    transition {
      days          = var.lifecycle_standard_ia_days
      storage_class = "STANDARD_IA"
    }
    transition {
      days          = var.lifecycle_glacier_days
      storage_class = "GLACIER_IR"
    }
    noncurrent_version_transition {
      noncurrent_days = var.lifecycle_standard_ia_days
      storage_class   = "STANDARD_IA"
    }
    noncurrent_version_transition {
      noncurrent_days = var.lifecycle_glacier_days
      storage_class   = "GLACIER_IR"
    }
    dynamic "expiration" {
      for_each = var.lifecycle_expire_days == 0 ? [] : [1]
      content { days = var.lifecycle_expire_days }
    }
  }
}

# Minimal bucket policy stub (no public access). IAM roles get access via policies in iam module.
data "aws_iam_policy_document" "bucket" {
  statement {
    sid     = "DenyNonSSL"
    effect  = "Deny"
    actions = ["s3:*"]
    principals { type = "*"; identifiers = ["*"] }
    resources = [
      aws_s3_bucket.reports.arn,
      "${aws_s3_bucket.reports.arn}/*"
    ]
    condition {
      test     = "Bool"
      variable = "aws:SecureTransport"
      values   = ["false"]
    }
  }
}

resource "aws_s3_bucket_policy" "reports" {
  bucket = aws_s3_bucket.reports.id
  policy = data.aws_iam_policy_document.bucket.json
}

output "bucket_name" { value = aws_s3_bucket.reports.bucket }
output "bucket_arn"  { value = aws_s3_bucket.reports.arn }
output "kms_key_arn" { value = aws_kms_key.s3.arn }
