# HealthCommerce AWS EKS Deployment Guide

## Overview
This guide documents the complete setup for deploying the HealthCommerce microservices platform to AWS EKS using Terraform, Helm, and Istio service mesh.

## Architecture

### Infrastructure Components
- **VPC**: New VPC with public/private subnets across multiple AZs
- **EKS Cluster**: Kubernetes 1.29 with mixed compute strategy
  - Managed Node Groups (t3.medium instances, 2-5 nodes)
  - Fargate profiles for selected namespaces
- **ECR Repositories**: One per microservice with lifecycle policies
- **Istio Service Mesh**: Traffic management and observability
- **Helm**: Application packaging and deployment

### Microservices
- `api-gateway` (port 4004)
- `auth-service` (port 4005)
- `patient-service` (port 4000)
- `billing-service` (port 4001)
- `analytics-service` (port 4010)
- `payment-service` (port 4002) - **NEW: Stripe payment integration**

## Prerequisites

- Terraform 1.5+
- AWS CLI (authenticated)
- Docker
- kubectl
- make (optional, for shortcuts)
- Java 21 (for building services)
- Maven 3.8+

## Project Structure

```
healthcommerce-aws-stack/
├── pom.xml                          # Root aggregator POM
├── Makefile                         # Deployment shortcuts
├── infrastructure/
│   ├── terraform/                   # Terraform IaC
│   │   ├── versions.tf             # Provider versions
│   │   ├── variables.tf            # Input variables
│   │   ├── variables.auto.tfvars   # Auto-loaded defaults
│   │   ├── terraform.tfvars.example # Example overrides
│   │   ├── providers.tf            # AWS/K8s/Helm providers
│   │   ├── vpc.tf                  # VPC module
│   │   ├── eks.tf                  # EKS cluster + node groups
│   │   ├── ecr.tf                  # ECR repos + lifecycle
│   │   ├── helm.tf                 # Istio + app Helm releases
│   │   ├── outputs.tf              # Terraform outputs
│   │   ├── main.tf                 # Locals
│   │   └── helm-values/
│   │       ├── healthcommerce-values.tpl.yaml  # Templated values
│   │       └── istio-gateway-values.yaml
│   └── scripts/
│       ├── ecr-login.sh            # ECR authentication
│       ├── build-and-push.sh       # Build/push images
│       ├── deploy-with-tag.sh      # Deploy specific tag
│       └── create-pull-secret.sh   # K8s pull secret helper
├── deploy/
│   └── helm/
│       └── healthcommerce/         # Helm chart
│           ├── Chart.yaml
│           ├── values.yaml
│           ├── templates/
│           │   ├── _helpers.tpl
│           │   ├── namespace.yaml
│           │   ├── configmap.yaml
│           │   ├── deployment.yaml
│           │   ├── service.yaml
│           │   ├── serviceaccount.yaml
│           │   ├── istio-gateway.yaml
│           │   └── rollout-config.yaml
└── [services]/                     # Microservice directories
    ├── Dockerfile
    ├── pom.xml
    └── src/
```

## Step-by-Step Deployment

### Step 1: Build All Maven Projects

```bash
# From repository root
mvn clean install
```

This builds all microservices defined in the root aggregator POM.

### Step 2: Configure Terraform Variables

Create `infrastructure/terraform/terraform.tfvars` or edit `variables.auto.tfvars`:

```hcl
aws_region   = "us-east-1"
cluster_name = "healthcommerce-eks"
eks_version  = "1.29"

vpc_cidr = "10.0.0.0/16"

# Node group configuration
node_instance_types = ["t3.medium"]
node_min_size       = 2
node_max_size       = 5
node_desired_size   = 3

# Fargate namespaces
fargate_namespaces = ["fargate"]

# Image configuration
image_tag               = "latest"
ecr_image_retention_count = 30

# Per-service tag overrides (optional)
image_tags = {}

# Image pull secrets (optional)
image_pull_secrets = []

# Tags for AWS resources
tags = {
  Project = "healthcommerce"
  Env     = "production"
}
```

### Step 3: Initialize and Apply Terraform

```bash
cd infrastructure/terraform

# Initialize Terraform
terraform init

# Review the plan
terraform plan

# Apply (creates VPC, EKS, ECR, installs Istio)
terraform apply
```

**What gets provisioned:**
- VPC with public/private subnets
- EKS cluster with managed node group + Fargate profiles
- 5 ECR repositories (one per service)
- Istio control plane (base, istiod, ingress gateway)
- Kubernetes namespaces (healthcommerce, fargate)

### Step 4: Configure kubectl

```bash
aws eks update-kubeconfig --region us-east-1 --name healthcommerce-eks

# Verify cluster access
kubectl get nodes
kubectl get namespaces
```

### Step 5: Build and Push Container Images

```bash
# From repository root
cd infrastructure/scripts

# Login to ECR
./ecr-login.sh

# Build and push all service images
IMAGE_TAG=v1.0.0 ./build-and-push.sh
```

**Per-service tag overrides (optional):**
```bash
IMAGE_TAG=latest \
API_GATEWAY_TAG=v1.0.1 \
AUTH_SERVICE_TAG=v1.0.2 \
PATIENT_SERVICE_TAG=v1.0.3 \
BILLING_SERVICE_TAG=v1.0.4 \
ANALYTICS_SERVICE_TAG=v1.0.5 \
PAYMENT_SERVICE_TAG=v1.0.6 \
./build-and-push.sh
```

### Step 6: Create Image Pull Secret (Optional)

If using private registries or cross-account ECR:

```bash
cd infrastructure/scripts
AWS_REGION=us-east-1 NAMESPACE=healthcommerce SECRET_NAME=ecr-pull-secret \
./create-pull-secret.sh
```

Then update `terraform.tfvars`:
```hcl
image_pull_secrets = [
  { name = "ecr-pull-secret" }
]
```

And re-apply Terraform:
```bash
cd infrastructure/terraform
terraform apply
```

### Step 7: Deploy Application with Updated Image Tags

After building/pushing new images:

```bash
cd infrastructure/scripts
IMAGE_TAG=v1.0.0 ./deploy-with-tag.sh v1.0.0
```

Or use the combined build/push/apply workflow:

```bash
IMAGE_TAG=v1.0.0 \
APPLY_TERRAFORM=true \
CHECK_PULL_SECRET=false \
./build-and-push.sh
```

### Step 8: Verify Deployment

```bash
# Check pods
kubectl get pods -n healthcommerce

# Check services
kubectl get svc -n healthcommerce

# Check Istio gateway
kubectl get svc -n istio-system

# Get the load balancer URL
kubectl get svc -n istio-system istio-ingress-gateway -o jsonpath='{.status.loadBalancer.ingress[0].hostname}'
```

## Makefile Shortcuts

All commands can be run from the repository root using make:

```bash
# Show all available targets
make help

# Terraform operations
make tf-init
make tf-plan
make tf-apply

# Build and push images
make build-push IMAGE_TAG=v1.0.0

# Build, push, and apply Terraform (with pull-secret check)
make build-push-apply IMAGE_TAG=v1.0.0

# Deploy specific tag
make deploy-tag IMAGE_TAG=v1.0.0

# Create pull secret
make create-pull-secret

# Update kubeconfig
make kubeconfig
```

## Configuration Details

### Terraform Variables

| Variable | Description | Default |
|----------|-------------|---------|
| `aws_region` | AWS region | `us-east-1` |
| `cluster_name` | EKS cluster name | `healthcommerce-eks` |
| `eks_version` | Kubernetes version | `1.29` |
| `vpc_cidr` | VPC CIDR block | `10.0.0.0/16` |
| `node_instance_types` | EC2 instance types | `["t3.medium"]` |
| `node_min_size` | Min node count | `2` |
| `node_max_size` | Max node count | `5` |
| `node_desired_size` | Desired node count | `3` |
| `fargate_namespaces` | Fargate-enabled namespaces | `["fargate"]` |
| `image_tag` | Default image tag | `latest` |
| `image_tags` | Per-service tag overrides | `{}` |
| `ecr_image_retention_count` | Images to retain | `30` |
| `image_pull_secrets` | K8s pull secrets | `[]` |

### Environment Variables for Scripts

| Variable | Description | Default |
|----------|-------------|---------|
| `AWS_REGION` | AWS region | `us-east-1` |
| `AWS_ACCOUNT_ID` | AWS account ID | Auto-detected |
| `IMAGE_TAG` | Global image tag | `latest` |
| `API_GATEWAY_TAG` | api-gateway tag | `$IMAGE_TAG` |
| `AUTH_SERVICE_TAG` | auth-service tag | `$IMAGE_TAG` |
| `PATIENT_SERVICE_TAG` | patient-service tag | `$IMAGE_TAG` |
| `BILLING_SERVICE_TAG` | billing-service tag | `$IMAGE_TAG` |
| `ANALYTICS_SERVICE_TAG` | analytics-service tag | `$IMAGE_TAG` |
| `PAYMENT_SERVICE_TAG` | payment-service tag | `$IMAGE_TAG` |
| `APPLY_TERRAFORM` | Auto-apply after push | `false` |
| `CHECK_PULL_SECRET` | Verify secret exists | `false` |
| `NAMESPACE` | K8s namespace | `healthcommerce` |
| `SECRET_NAME` | Pull secret name | `ecr-pull-secret` |

## Key Features

### 1. ECR Lifecycle Policies
Each repository retains the last 30 images (configurable via `ecr_image_retention_count`).

### 2. Automatic Image Repository Injection
Terraform automatically injects ECR repository URLs into Helm values. No manual configuration needed.

### 3. Per-Service Image Tags
Override individual service tags via:
- Terraform variables (`image_tags` map)
- Environment variables (`API_GATEWAY_TAG`, etc.)

### 4. Image Pull Secrets
Support for private registries via:
- K8s secrets created with `create-pull-secret.sh`
- Referenced in Terraform via `image_pull_secrets`

### 5. Istio Service Mesh
- Automatic sidecar injection in `healthcommerce` namespace
- Gateway exposes `api-gateway` via LoadBalancer
- mTLS in PERMISSIVE mode
- ConfigMaps for service configuration

### 6. Mixed Compute Strategy
- **Managed Node Groups**: General workloads
- **Fargate**: Namespaces specified in `fargate_namespaces`

## Common Operations

### Update a Single Service

```bash
# Build and push only one service
cd patient-service
docker build -t $AWS_ACCOUNT_ID.dkr.ecr.us-east-1.amazonaws.com/patient-service:v2.0.0 .
docker push $AWS_ACCOUNT_ID.dkr.ecr.us-east-1.amazonaws.com/patient-service:v2.0.0

# Update via Terraform
cd ../infrastructure/terraform
terraform apply -var "image_tags={patient-service=\"v2.0.0\"}"
```

### Scale Node Group

Edit `variables.auto.tfvars`:
```hcl
node_desired_size = 5
```

Apply:
```bash
cd infrastructure/terraform
terraform apply
```

### Add a New Service

1. Add ECR repository to `infrastructure/terraform/ecr.tf`:
```hcl
locals {
  ecr_repositories = [
    "analytics-service",
    "api-gateway",
    "auth-service",
    "billing-service",
    "patient-service",
    "payment-service",  # Add here
    "new-service"  # Add here
  ]
}
```

2. Add service to Helm values template (`helm-values/healthcommerce-values.tpl.yaml`):
```yaml
  - name: new-service
    image:
      repository: ${image_repos["new-service"]}
      tag: ${lookup(image_tags, "new-service", image_tag)}
    port: 4020
    containerPort: 4020
```

3. Apply Terraform:
```bash
terraform apply
```

### Rotate Image Pull Secret

```bash
cd infrastructure/scripts
./create-pull-secret.sh
```

Secrets expire after 12 hours. Consider setting up a CronJob for automatic rotation.

## Troubleshooting

### Pods Not Starting

```bash
# Check pod events
kubectl describe pod <pod-name> -n healthcommerce

# Check logs
kubectl logs <pod-name> -n healthcommerce

# Check Istio sidecar logs
kubectl logs <pod-name> -c istio-proxy -n healthcommerce
```

### Image Pull Errors

```bash
# Verify ECR authentication
aws ecr get-login-password --region us-east-1

# Check pull secret
kubectl get secret ecr-pull-secret -n healthcommerce -o yaml

# Recreate secret
cd infrastructure/scripts
./create-pull-secret.sh
```

### Terraform State Issues

```bash
# Refresh state
terraform refresh

# Import existing resource (example)
terraform import aws_ecr_repository.service["api-gateway"] api-gateway
```

### EKS Access Issues

```bash
# Verify IAM permissions
aws sts get-caller-identity

# Update kubeconfig
aws eks update-kubeconfig --region us-east-1 --name healthcommerce-eks

# Check EKS cluster status
aws eks describe-cluster --name healthcommerce-eks --region us-east-1
```

## Security Considerations

1. **IAM Roles**: EKS nodes use managed IAM roles with least privilege
2. **VPC Security**: Services run in private subnets
3. **Image Scanning**: ECR scan-on-push enabled for all repositories
4. **Secrets Management**: Use AWS Secrets Manager or Parameter Store for sensitive data
5. **Network Policies**: Consider adding K8s NetworkPolicies for pod-to-pod communication
6. **mTLS**: Istio provides encrypted service-to-service communication

## Cost Optimization

1. **Node Group Auto-scaling**: Configured with min/max/desired sizes
2. **Fargate**: Pay only for pod CPU/memory usage
3. **ECR Lifecycle**: Automatically removes old images
4. **NAT Gateway**: Single NAT gateway (change `single_nat_gateway = false` for HA)
5. **Spot Instances**: Consider adding spot instance node groups

## Monitoring and Observability

### Istio Dashboards

```bash
# Install Kiali, Prometheus, Grafana (optional)
kubectl apply -f https://raw.githubusercontent.com/istio/istio/release-1.20/samples/addons/kiali.yaml
kubectl apply -f https://raw.githubusercontent.com/istio/istio/release-1.20/samples/addons/prometheus.yaml
kubectl apply -f https://raw.githubusercontent.com/istio/istio/release-1.20/samples/addons/grafana.yaml

# Port-forward Kiali
kubectl port-forward -n istio-system svc/kiali 20001:20001
```

### CloudWatch Container Insights

Enable via EKS add-on or manual installation for cluster/pod metrics.

## CI/CD Integration

### GitHub Actions Example

```yaml
name: Deploy to EKS

on:
  push:
    branches: [main]

jobs:
  deploy:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v3
      
      - name: Configure AWS credentials
        uses: aws-actions/configure-aws-credentials@v2
        with:
          aws-access-key-id: ${{ secrets.AWS_ACCESS_KEY_ID }}
          aws-secret-access-key: ${{ secrets.AWS_SECRET_ACCESS_KEY }}
          aws-region: us-east-1
      
      - name: Build and push
        env:
          IMAGE_TAG: ${{ github.sha }}
        run: |
          cd infrastructure/scripts
          ./ecr-login.sh
          IMAGE_TAG=$IMAGE_TAG ./build-and-push.sh
      
      - name: Deploy
        env:
          IMAGE_TAG: ${{ github.sha }}
        run: |
          cd infrastructure/scripts
          IMAGE_TAG=$IMAGE_TAG ./deploy-with-tag.sh $IMAGE_TAG
```

## Next Steps

1. **Set up monitoring**: CloudWatch, Prometheus, Grafana
2. **Configure auto-scaling**: HPA for pods, Cluster Autoscaler for nodes
3. **Implement GitOps**: ArgoCD or Flux for declarative deployments
4. **Add observability**: Distributed tracing with Jaeger/X-Ray
5. **Backup strategy**: Velero for cluster backups
6. **Disaster recovery**: Multi-region setup

## References

- [Terraform AWS EKS Module](https://registry.terraform.io/modules/terraform-aws-modules/eks/aws)
- [Terraform AWS VPC Module](https://registry.terraform.io/modules/terraform-aws-modules/vpc/aws)
- [Istio Documentation](https://istio.io/latest/docs/)
- [Helm Documentation](https://helm.sh/docs/)
- [EKS Best Practices](https://aws.github.io/aws-eks-best-practices/)

## Support

For issues or questions:
1. Check the troubleshooting section
2. Review Terraform/Kubernetes logs
3. Consult AWS EKS documentation

---

**Document Version**: 1.0  
**Last Updated**: February 20, 2026  
**Author**: DevOps Team
