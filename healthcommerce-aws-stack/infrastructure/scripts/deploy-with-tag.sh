#!/usr/bin/env bash
set -euo pipefail

IMAGE_TAG="${1:-}"
if [[ -z "$IMAGE_TAG" ]]; then
  echo "Usage: $0 <image_tag>"
  exit 1
fi

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
TERRAFORM_DIR="$REPO_ROOT/infrastructure/terraform"

API_GATEWAY_TAG="${API_GATEWAY_TAG:-$IMAGE_TAG}"
AUTH_SERVICE_TAG="${AUTH_SERVICE_TAG:-$IMAGE_TAG}"
PATIENT_SERVICE_TAG="${PATIENT_SERVICE_TAG:-$IMAGE_TAG}"
BILLING_SERVICE_TAG="${BILLING_SERVICE_TAG:-$IMAGE_TAG}"
ANALYTICS_SERVICE_TAG="${ANALYTICS_SERVICE_TAG:-$IMAGE_TAG}"
PAYMENT_SERVICE_TAG="${PAYMENT_SERVICE_TAG:-$IMAGE_TAG}"

NAMESPACE="${NAMESPACE:-healthcommerce}"
SECRET_NAME="${SECRET_NAME:-ecr-pull-secret}"
CHECK_PULL_SECRET="${CHECK_PULL_SECRET:-false}"

image_tags_json=$(printf '{"api-gateway":"%s","auth-service":"%s","patient-service":"%s","billing-service":"%s","analytics-service":"%s","payment-service":"%s"}' \
  "$API_GATEWAY_TAG" \
  "$AUTH_SERVICE_TAG" \
  "$PATIENT_SERVICE_TAG" \
  "$BILLING_SERVICE_TAG" \
  "$ANALYTICS_SERVICE_TAG" \
  "$PAYMENT_SERVICE_TAG")

if [[ "$CHECK_PULL_SECRET" == "true" ]]; then
  echo "Checking image pull secret '$SECRET_NAME' in namespace '$NAMESPACE'"
  kubectl -n "$NAMESPACE" get secret "$SECRET_NAME" >/dev/null
fi

(cd "$TERRAFORM_DIR" && terraform apply -auto-approve \
  -var "image_tag=$IMAGE_TAG" \
  -var "image_tags=$image_tags_json")
