terraform {
  required_version = ">= 1.7.0"
  required_providers { aws = { source = "hashicorp/aws", version = "~> 5.60" } }
}

provider "aws" { region = var.region }

# DLQ
resource "aws_sqs_queue" "dlq" {
  name                      = "${var.name}-dlq.fifo"
  fifo_queue                = true
  content_based_deduplication = false
  message_retention_seconds = var.dlq_retention_seconds
  kms_master_key_id         = "alias/aws/sqs"
}

# Main FIFO queue
resource "aws_sqs_queue" "main" {
  name                        = "${var.name}.fifo"
  fifo_queue                  = true
  content_based_deduplication = false # we set explicit dedup id = jobId
  visibility_timeout_seconds  = var.visibility_timeout_seconds
  receive_wait_time_seconds   = var.receive_wait_time_seconds
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.dlq.arn
    maxReceiveCount     = var.max_receive_count
  })
  kms_master_key_id = "alias/aws/sqs"
}

output "queue_url" { value = aws_sqs_queue.main.id }
output "queue_arn" { value = aws_sqs_queue.main.arn }
output "dlq_url"   { value = aws_sqs_queue.dlq.id }
output "dlq_arn"   { value = aws_sqs_queue.dlq.arn }
