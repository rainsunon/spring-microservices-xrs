# Payment Service

This service provides payment processing capabilities using Stripe integration.

## Features

- Create payment intents
- Confirm payments
- Process refunds
- Check payment status
- gRPC API for internal service communication

## Configuration

Set the following environment variables:

```bash
STRIPE_API_KEY=sk_test_your_stripe_test_key
STRIPE_WEBHOOK_SECRET=whsec_your_webhook_secret
```

## API

The service exposes a gRPC API on port 9002:

### CreatePaymentIntent
Creates a new payment intent with Stripe.

### ConfirmPayment
Confirms a payment with a payment method.

### RefundPayment
Processes a refund for a completed payment.

### GetPaymentStatus
Retrieves the current status of a payment.

## Integration with Billing Service

The billing service integrates with this payment service via gRPC to handle payment operations.

## Testing

Use Stripe test API keys for development:
- https://stripe.com/docs/keys#test-live-modes

