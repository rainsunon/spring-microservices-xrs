# EKS + Terraform + Helm (Istio)

This setup provisions a new VPC, an EKS cluster with **managed nodes + Fargate**, and installs Istio plus the HealthCommerce Helm chart.

## Prerequisites
- Terraform 1.5+
- AWS CLI authenticated to your account
- kubectl (optional, for verification)
- Docker (for image build/push)

## Deploy
From `infrastructure/terraform`:

```zsh
terraform init
terraform apply
```

## Configure images
Repositories are injected automatically from ECR outputs. Set a global image tag with `image_tag`, or override per-service tags with `image_tags` in `variables.auto.tfvars` or `terraform.tfvars`.

You can also override per-service tags via environment variables when running scripts:
- `API_GATEWAY_TAG`, `AUTH_SERVICE_TAG`, `PATIENT_SERVICE_TAG`, `BILLING_SERVICE_TAG`, `ANALYTICS_SERVICE_TAG`

To use private registry credentials, set `global.imagePullSecrets` in the Helm values (or add it to the Terraform template file).

If you use private registries, create a pull secret and reference it via `image_pull_secrets`.

```zsh
AWS_REGION=us-east-1 NAMESPACE=healthcommerce SECRET_NAME=ecr-pull-secret \
/Users/ruisun/xrs-cloud-native/zx-vibe-coding/healthcommerce-aws-stack/infrastructure/scripts/create-pull-secret.sh
```

Then set in `variables.auto.tfvars` or `terraform.tfvars`:

```hcl
image_pull_secrets = [
  { name = "ecr-pull-secret" }
]
```

## Build and push images to ECR
Terraform creates ECR repositories for each service. Build and push images with:

```zsh
/Users/ruisun/xrs-cloud-native/zx-vibe-coding/healthcommerce-aws-stack/infrastructure/scripts/build-and-push.sh
```

## Auto-update Helm release on new image tag
After pushing images, you can automatically update the Helm release by setting `APPLY_TERRAFORM=true`:

```zsh
IMAGE_TAG=latest APPLY_TERRAFORM=true \
/Users/ruisun/xrs-cloud-native/zx-vibe-coding/healthcommerce-aws-stack/infrastructure/scripts/build-and-push.sh
```

Or apply an updated tag directly:

```zsh
/Users/ruisun/xrs-cloud-native/zx-vibe-coding/healthcommerce-aws-stack/infrastructure/scripts/deploy-with-tag.sh latest
```

## Verify
```zsh
aws eks update-kubeconfig --region us-east-1 --name healthcommerce-eks
kubectl get pods -n healthcommerce
kubectl get svc -n istio-system
```

## Notes
- The Istio ingress gateway is exposed as a LoadBalancer.
- Update `variables.tf` to change region, node sizes, and CIDRs.
- Use `image_tags` to override individual service tags if needed.

## ECR lifecycle
Each ECR repository retains the latest `ecr_image_retention_count` images (default: 30).

## Helm image wiring
Terraform renders Helm values from ECR outputs, so repositories are injected automatically.
Set the image tag with `image_tag` in `variables.auto.tfvars` or `terraform.tfvars`.

You can force a pull-secret check before applying Terraform by setting `CHECK_PULL_SECRET=true` in the scripts.

## Makefile shortcuts
From repo root:

```zsh
make tf-init
make tf-apply
make build-push IMAGE_TAG=latest
make create-pull-secret
make deploy-tag IMAGE_TAG=latest
```
