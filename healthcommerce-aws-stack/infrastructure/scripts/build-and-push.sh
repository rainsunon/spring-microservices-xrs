#!/usr/bin/env bash
set -euo pipefail

AWS_REGION="${AWS_REGION:-us-east-1}"
AWS_ACCOUNT_ID="${AWS_ACCOUNT_ID:-$(aws sts get-caller-identity --query Account --output text)}"
IMAGE_TAG="${IMAGE_TAG:-latest}"
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

services=(
  "analytics-service"
  "api-gateway"
  "auth-service"
  "billing-service"
  "patient-service"
  "payment-service"
)

declare -A service_tags=(
  ["api-gateway"]="${API_GATEWAY_TAG:-$IMAGE_TAG}"
  ["auth-service"]="${AUTH_SERVICE_TAG:-$IMAGE_TAG}"
  ["patient-service"]="${PATIENT_SERVICE_TAG:-$IMAGE_TAG}"
  ["billing-service"]="${BILLING_SERVICE_TAG:-$IMAGE_TAG}"
  ["analytics-service"]="${ANALYTICS_SERVICE_TAG:-$IMAGE_TAG}"
  ["payment-service"]="${PAYMENT_SERVICE_TAG:-$IMAGE_TAG}"
)

"$REPO_ROOT/infrastructure/scripts/ecr-login.sh"

for service in "${services[@]}"; do
  service_dir="$REPO_ROOT/$service"
  tag="${service_tags[$service]}"
  image_uri="$AWS_ACCOUNT_ID.dkr.ecr.$AWS_REGION.amazonaws.com/$service:$tag"

  if [[ ! -f "$service_dir/Dockerfile" ]]; then
    echo "Skipping $service (no Dockerfile found)"
    continue
  fi

  echo "Building $image_uri"
  docker build -t "$image_uri" "$service_dir"
  echo "Pushing $image_uri"
  docker push "$image_uri"

done

APPLY_TERRAFORM="${APPLY_TERRAFORM:-false}"
TERRAFORM_DIR="$REPO_ROOT/infrastructure/terraform"
NAMESPACE="${NAMESPACE:-healthcommerce}"
SECRET_NAME="${SECRET_NAME:-ecr-pull-secret}"
CHECK_PULL_SECRET="${CHECK_PULL_SECRET:-false}"

if [[ "$APPLY_TERRAFORM" == "true" ]]; then
  if [[ "$CHECK_PULL_SECRET" == "true" ]]; then
    echo "Checking image pull secret '$SECRET_NAME' in namespace '$NAMESPACE'"
    kubectl -n "$NAMESPACE" get secret "$SECRET_NAME" >/dev/null
  fi
  echo "Applying Terraform with image_tag=$IMAGE_TAG and image_tags overrides"
  image_tags_json=$(printf '{"api-gateway":"%s","auth-service":"%s","patient-service":"%s","billing-service":"%s","analytics-service":"%s","payment-service":"%s"}' \
    "${service_tags[api-gateway]}" \
    "${service_tags[auth-service]}" \
    "${service_tags[patient-service]}" \
    "${service_tags[billing-service]}" \
    "${service_tags[analytics-service]}" \
    "${service_tags[payment-service]}")
  (cd "$TERRAFORM_DIR" && terraform apply -auto-approve \
    -var "image_tag=$IMAGE_TAG" \
    -var "image_tags=$image_tags_json")
fi
