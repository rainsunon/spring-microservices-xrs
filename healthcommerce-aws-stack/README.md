# HealthCommerce AWS Stack

Cloud-Native Health-Commerce platform on AWS: Java microservices (Spring Boot) for patient management, billing, analytics, and authentication. Deployed on **AWS EKS** with **Terraform**, **Helm**, and **Istio** service mesh.

## 🏗️ Architecture

- **Infrastructure**: VPC, EKS (managed nodes + Fargate), ECR
- **Services**: 6 microservices with REST/gRPC APIs
- **Service Mesh**: Istio for traffic management and observability
- **Deployment**: Terraform + Helm with auto-wired ECR repositories
- **CI/CD Ready**: Build/push/deploy scripts with Makefile shortcuts

## 🚀 Quick Start

```bash
# 1. Build all services
mvn clean install

# 2. Initialize and apply Terraform
cd infrastructure/terraform
terraform init
terraform apply

# 3. Build and push images
cd ../scripts
./build-and-push.sh

# 4. Verify deployment
kubectl get pods -n healthcommerce
```

**Or use Make:**
```bash
make tf-init
make tf-apply
make build-push-apply IMAGE_TAG=latest
```

## 📚 Documentation

- **[Deployment Guide](DEPLOYMENT_GUIDE.md)**: Complete step-by-step instructions
- **[Terraform README](infrastructure/terraform/README.md)**: Infrastructure details
- **[Helm Chart](deploy/helm/healthcommerce/README.md)**: Application configuration

## 🎯 Features

- ✅ Multi-module Maven build
- ✅ AWS EKS with mixed compute (EC2 + Fargate)
- ✅ ECR lifecycle policies (automatic image cleanup)
- ✅ Automatic image repository injection via Terraform
- ✅ Per-service image tag overrides
- ✅ Image pull secrets support
- ✅ Istio service mesh with mTLS
- ✅ ConfigMaps for service configuration
- ✅ Makefile shortcuts for common operations

## 🛠️ Tech Stack

| Component | Technology |
|-----------|------------|
| Language | Java 21 |
| Framework | Spring Boot 3.x |
| Build | Maven 3.8+ |
| Containers | Docker |
| Orchestration | Kubernetes (EKS 1.29) |
| Service Mesh | Istio |
| IaC | Terraform 1.5+ |
| Packaging | Helm 3 |
| Registry | AWS ECR |

## 📦 Services

| Service | Port | Description |
|---------|------|-------------|
| api-gateway | 4004 | API Gateway with JWT validation |
| auth-service | 4005 | Authentication and authorization |
| patient-service | 4000 | Patient management |
| billing-service | 4001 | Billing and payments (gRPC) |
| analytics-service | 4010 | Analytics and reporting |
| payment-service | 4002 | Payment processing with Stripe integration |

## 🔧 Prerequisites

- AWS CLI (authenticated)
- Terraform 1.5+
- kubectl
- Docker
- Java 21
- Maven 3.8+
- make (optional)

## 📝 Configuration

Key Terraform variables in `infrastructure/terraform/variables.auto.tfvars`:

```hcl
aws_region              = "us-east-1"
cluster_name            = "healthcommerce-eks"
node_instance_types     = ["t3.medium"]
node_desired_size       = 3
image_tag               = "latest"
ecr_image_retention_count = 30
```

## 🎓 Common Operations

### Deploy a new version
```bash
make build-push-apply IMAGE_TAG=v2.0.0
```

### Update a single service
```bash
PATIENT_SERVICE_TAG=v2.1.0 make deploy-tag IMAGE_TAG=latest
```

### Scale nodes
```bash
# Edit variables.auto.tfvars, then:
make tf-apply
```

### Create image pull secret
```bash
make create-pull-secret
```

## 🔍 Monitoring

Access the Istio ingress gateway:
```bash
kubectl get svc -n istio-system istio-ingress-gateway
```

View pod logs:
```bash
kubectl logs -n healthcommerce <pod-name> -f
```

## 📊 Project Stats

- **Uptime**: 99.9% SLA target
- **Services**: 6 microservices
- **Languages**: Java 21
- **Container Images**: Auto-built and versioned
- **Infrastructure**: Fully automated with Terraform

## 🤝 Contributing

See [DEPLOYMENT_GUIDE.md](DEPLOYMENT_GUIDE.md) for detailed development and deployment workflows.

## 📄 License

Proprietary - All rights reserved
