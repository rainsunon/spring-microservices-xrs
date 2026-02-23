terraform {
  required_version = ">= 1.7.0"
  required_providers { aws = { source = "hashicorp/aws", version = "~> 5.60" } }
}

provider "aws" { region = var.region }

# -----------------------------
# API Role: send to SQS, presign reads from S3 (no write)
# -----------------------------
data "aws_iam_policy_document" "api_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals { type = "Service", identifiers = ["ecs-tasks.amazonaws.com", "ec2.amazonaws.com"] }
  }
}

resource "aws_iam_role" "api" {
  name               = "${var.name}-api-role"
  assume_role_policy = data.aws_iam_policy_document.api_assume.json
}

data "aws_iam_policy_document" "api" {
  statement {
    sid     = "SqsSend"
    actions = ["sqs:SendMessage"]
    resources = [var.sqs_queue_arn]
  }
  statement {
    sid     = "S3ReadPresign"
    actions = ["s3:GetObject", "s3:ListBucket"]
    resources = [
      var.s3_bucket_arn,
      "${var.s3_bucket_arn}/${var.s3_prefix}*"
    ]
  }
  statement {
    sid     = "KmsDecryptForPresign"
    actions = ["kms:Decrypt", "kms:DescribeKey"]
    resources = [var.kms_key_arn]
  }
}

resource "aws_iam_policy" "api" {
  name   = "${var.name}-api-pol"
  policy = data.aws_iam_policy_document.api.json
}

resource "aws_iam_role_policy_attachment" "api_attach" {
  role       = aws_iam_role.api.name
  policy_arn = aws_iam_policy.api.arn
}

# -----------------------------
# Worker Role: consume SQS, put to S3, decrypt via KMS
# -----------------------------
data "aws_iam_policy_document" "worker_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals { type = "Service", identifiers = ["ecs-tasks.amazonaws.com", "ec2.amazonaws.com"] }
  }
}

resource "aws_iam_role" "worker" {
  name               = "${var.name}-worker-role"
  assume_role_policy = data.aws_iam_policy_document.worker_assume.json
}

data "aws_iam_policy_document" "worker" {
  statement {
    sid      = "SqsConsume"
    actions  = ["sqs:ReceiveMessage","sqs:DeleteMessage","sqs:ChangeMessageVisibility","sqs:GetQueueAttributes","sqs:GetQueueUrl"]
    resources = [var.sqs_queue_arn]
  }
  statement {
    sid     = "S3WriteRead"
    actions = ["s3:PutObject","s3:PutObjectTagging","s3:GetObject","s3:ListBucket"]
    resources = [
      var.s3_bucket_arn,
      "${var.s3_bucket_arn}/${var.s3_prefix}*"
    ]
  }
  statement {
    sid     = "KmsEncryptDecrypt"
    actions = ["kms:Encrypt","kms:Decrypt","kms:GenerateDataKey","kms:DescribeKey"]
    resources = [var.kms_key_arn]
  }
}

resource "aws_iam_policy" "worker" {
  name   = "${var.name}-worker-pol"
  policy = data.aws_iam_policy_document.worker.json
}

resource "aws_iam_role_policy_attachment" "worker_attach" {
  role       = aws_iam_role.worker.name
  policy_arn = aws_iam_policy.worker.arn
}

output "api_role_arn"    { value = aws_iam_role.api.arn }
output "worker_role_arn" { value = aws_iam_role.worker.arn }
