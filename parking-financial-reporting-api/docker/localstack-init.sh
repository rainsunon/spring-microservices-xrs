#!/usr/bin/env bash
# LocalStack ready hook: create S3 bucket and SQS queue for dev.
# This script runs automatically because it's mounted to:
#   /etc/localstack/init/ready.d/10-init.sh

set -euo pipefail

AWS_REGION="${AWS_REGION:-us-east-1}"
ACCOUNT_ID="000000000000"

BUCKET="${AWS_S3_BUCKET:-parking-reports}"
QUEUE_NAME="${AWS_SQS_QUEUE_NAME:-reporting-jobs.fifo}"

echo "[localstack-init] region=${AWS_REGION} bucket=${BUCKET} queue=${QUEUE_NAME}"

# Create S3 bucket (idempotent)
if awslocal s3 ls "s3://${BUCKET}" >/dev/null 2>&1; then
  echo "[localstack-init] bucket exists: ${BUCKET}"
else
  awslocal s3 mb "s3://${BUCKET}"
  # Optional: public block and lifecycle can be configured here if you want
  echo "[localstack-init] bucket created: ${BUCKET}"
fi

# Create SQS queue (FIFO recommended for idempotency & ordering per-tenant)
# - ContentBasedDeduplication=false because we pass explicit MessageDeduplicationId=jobId
ATTRS="FifoQueue=true,ContentBasedDeduplication=false,VisibilityTimeout=60,ReceiveMessageWaitTimeSeconds=20"

if awslocal sqs get-queue-url --queue-name "${QUEUE_NAME}" >/dev/null 2>&1; then
  echo "[localstack-init] queue exists: ${QUEUE_NAME}"
else
  awslocal sqs create-queue \
    --queue-name "${QUEUE_NAME}" \
    --attributes "${ATTRS}"
  echo "[localstack-init] queue created: ${QUEUE_NAME}"
fi

# Print the queue URL we expect apps to use
QUEUE_URL="http://localhost:4566/${ACCOUNT_ID}/${QUEUE_NAME}"
echo "[localstack-init] SQS queue URL: ${QUEUE_URL}"

# Optional: put a test message for smoke checks
# awslocal sqs send-message --queue-url "${QUEUE_URL}" --message-body '{"ping":"pong"}'

# Optional: create bucket policy (dev only) to allow full access from the default test creds
# cat > /tmp/bucket-policy.json <<EOF
# {
#   "Version": "2012-10-17",
#   "Statement": [{
#     "Sid": "AllowAllLocal",
#     "Effect": "Allow",
#     "Principal": "*",
#     "Action": "s3:*",
#     "Resource": ["arn:aws:s3:::${BUCKET}", "arn:aws:s3:::${BUCKET}/*"]
#   }]
# }
# EOF
# awslocal s3api put-bucket-policy --bucket "${BUCKET}" --policy file:///tmp/bucket-policy.json

echo "[localstack-init] done."
