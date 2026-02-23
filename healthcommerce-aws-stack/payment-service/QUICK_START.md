# Payment Service Quick Start Guide

## 🚀 Quick Deploy

### 1. Build the Service
```bash
cd payment-service
mvn clean install
```

### 2. Configure Stripe Keys
Get your test keys from [Stripe Dashboard](https://dashboard.stripe.com/test/apikeys):

```bash
export STRIPE_API_KEY=sk_test_your_test_key_here
export STRIPE_WEBHOOK_SECRET=whsec_your_webhook_secret_here
```

### 3. Run Locally
```bash
java -jar target/payment-service-0.0.1-SNAPSHOT.jar
```

The service will start on:
- HTTP: `http://localhost:4002`
- gRPC: `localhost:9002`

### 4. Test the Service

#### Health Check
```bash
curl http://localhost:4002/actuator/health
```

#### Create Payment Intent (REST API)
```bash
curl -X POST http://localhost:4002/api/payments/intent \
  -H "Content-Type: application/json" \
  -d '{
    "accountId": "ACC-12345",
    "amount": 5000,
    "currency": "usd",
    "description": "Medical consultation fee"
  }'
```

Expected Response:
```json
{
  "paymentIntentId": "pi_xxx",
  "clientSecret": "pi_xxx_secret_yyy",
  "status": "requires_payment_method"
}
```

#### Check Payment Status
```bash
curl http://localhost:4002/api/payments/status/pi_xxx
```

### 5. Test via Billing Service

Start billing service (in another terminal):
```bash
cd billing-service
export GRPC_CLIENT_PAYMENT_SERVICE_ADDRESS=static://localhost:9002
java -jar target/billing-service-0.0.1-SNAPSHOT.jar
```

Use grpcurl to test:
```bash
grpcurl -plaintext \
  -d '{"patient_id":"PT-123", "patient_name":"John Doe"}' \
  localhost:9001 billing.BillingService/CreateBillingAccount
```

This will automatically create a payment intent via the payment service.

## 🐳 Run with Docker

### Build Image
```bash
docker build -t payment-service:latest .
```

### Run Container
```bash
docker run -p 4002:4002 -p 9002:9002 \
  -e STRIPE_API_KEY=sk_test_your_key \
  payment-service:latest
```

## ☸️ Deploy to Kubernetes

### Option 1: Using Make (Recommended)
```bash
# From repository root
make build-push-apply IMAGE_TAG=v1.0.0
```

### Option 2: Manual Deploy
```bash
# Build and push to ECR
cd infrastructure/scripts
./ecr-login.sh
IMAGE_TAG=v1.0.0 ./build-and-push.sh

# Deploy
cd ../terraform
terraform apply -var "image_tags={payment-service=\"v1.0.0\"}"
```

### Verify Deployment
```bash
kubectl get pods -n healthcommerce -l app.kubernetes.io/name=payment-service
kubectl logs -n healthcommerce -l app.kubernetes.io/name=payment-service -f
```

## 🔧 Configuration

### Environment Variables
| Variable | Required | Description | Default |
|----------|----------|-------------|---------|
| `STRIPE_API_KEY` | Yes | Stripe API key | `sk_test_...` |
| `STRIPE_WEBHOOK_SECRET` | No | Webhook secret | - |
| `SERVER_PORT` | No | HTTP port | `4002` |
| `GRPC_SERVER_PORT` | No | gRPC port | `9002` |

### Kubernetes ConfigMap
The service automatically uses the ConfigMap created by Helm:
```yaml
APP_NAME: "payment-service"
```

### Kubernetes Secret (Production)
Create a secret for Stripe keys:
```bash
kubectl create secret generic stripe-secrets -n healthcommerce \
  --from-literal=STRIPE_API_KEY=sk_live_your_key \
  --from-literal=STRIPE_WEBHOOK_SECRET=whsec_your_secret
```

Update Helm values to use the secret:
```yaml
- name: payment-service
  env:
    - name: STRIPE_API_KEY
      valueFrom:
        secretKeyRef:
          name: stripe-secrets
          key: STRIPE_API_KEY
```

## 📊 Monitoring

### Health Endpoints
```bash
# Health
curl http://localhost:4002/actuator/health

# Metrics
curl http://localhost:4002/actuator/metrics

# Info
curl http://localhost:4002/actuator/info
```

### Logs
```bash
# Local
tail -f logs/payment-service.log

# Kubernetes
kubectl logs -n healthcommerce -l app.kubernetes.io/name=payment-service -f
```

## 🧪 Testing with Stripe Test Cards

Use these test cards for development:

| Card Number | Description |
|-------------|-------------|
| `4242 4242 4242 4242` | Successful payment |
| `4000 0000 0000 9995` | Declined card |
| `4000 0000 0000 9987` | Card declined (lost) |

- Any future expiry date (e.g., 12/34)
- Any 3-digit CVC
- Any postal code

## 🔍 Troubleshooting

### Service Won't Start
Check Stripe API key:
```bash
echo $STRIPE_API_KEY
```

### gRPC Connection Failed
Verify port is accessible:
```bash
nc -zv localhost 9002
```

### Billing Service Can't Connect
Check DNS/service name:
```bash
kubectl get svc -n healthcommerce payment-service
```

### Stripe API Errors
Check Stripe Dashboard for detailed error messages:
https://dashboard.stripe.com/test/logs

## 📚 Additional Resources

- [Stripe API Documentation](https://stripe.com/docs/api)
- [Stripe Test Mode](https://stripe.com/docs/testing)
- [gRPC Java Documentation](https://grpc.io/docs/languages/java/)
- [Spring Boot Actuator](https://docs.spring.io/spring-boot/docs/current/reference/html/actuator.html)

## 🎯 Next Steps

1. ✅ Service is running
2. ⬜ Configure production Stripe keys
3. ⬜ Set up Stripe webhooks
4. ⬜ Implement payment confirmation flow
5. ⬜ Add monitoring and alerting
6. ⬜ Set up load testing

---

**Need Help?** Check [PAYMENT_SERVICE_SUMMARY.md](PAYMENT_SERVICE_SUMMARY.md) for detailed implementation notes.

