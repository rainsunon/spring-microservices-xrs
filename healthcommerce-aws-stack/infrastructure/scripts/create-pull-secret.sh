#!/usr/bin/env bash
set -euo pipefail

AWS_REGION="${AWS_REGION:-us-east-1}"
AWS_ACCOUNT_ID="${AWS_ACCOUNT_ID:-$(aws sts get-caller-identity --query Account --output text)}"
NAMESPACE="${NAMESPACE:-healthcommerce}"
SECRET_NAME="${SECRET_NAME:-ecr-pull-secret}"

SERVER="$AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com"
PASSWORD="$(aws ecr get-login-password --region "$AWS_REGION")"

kubectl -n "$NAMESPACE" create secret docker-registry "$SECRET_NAME" \
  --docker-server="$SERVER" \
  --docker-username=AWS \
  --docker-password="$PASSWORD" \
  --dry-run=client -o yaml | kubectl apply -f -

echo "Created/updated image pull secret '$SECRET_NAME' in namespace '$NAMESPACE'"

