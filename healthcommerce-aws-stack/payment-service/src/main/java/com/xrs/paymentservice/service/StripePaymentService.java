package com.xrs.paymentservice.service;

import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.param.PaymentIntentConfirmParams;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.RefundCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class StripePaymentService {

  private static final Logger log = LoggerFactory.getLogger(StripePaymentService.class);

  /**
   * Create a PaymentIntent with Stripe
   */
  public PaymentIntent createPaymentIntent(String accountId, Long amount, String currency,
                                            String description, Map<String, String> metadata)
      throws StripeException {

    Map<String, String> enrichedMetadata = new HashMap<>(metadata);
    enrichedMetadata.put("account_id", accountId);

    PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
        .setAmount(amount)
        .setCurrency(currency)
        .setDescription(description)
        .putAllMetadata(enrichedMetadata)
        .setAutomaticPaymentMethods(
            PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                .setEnabled(true)
                .build()
        )
        .build();

    PaymentIntent paymentIntent = PaymentIntent.create(params);
    log.info("Created PaymentIntent: {} for account: {}", paymentIntent.getId(), accountId);

    return paymentIntent;
  }

  /**
   * Confirm a PaymentIntent with payment method
   */
  public PaymentIntent confirmPayment(String paymentIntentId, String paymentMethodId)
      throws StripeException {

    PaymentIntent paymentIntent = PaymentIntent.retrieve(paymentIntentId);

    PaymentIntentConfirmParams params = PaymentIntentConfirmParams.builder()
        .setPaymentMethod(paymentMethodId)
        .build();

    PaymentIntent confirmed = paymentIntent.confirm(params);
    log.info("Confirmed PaymentIntent: {} with status: {}", confirmed.getId(), confirmed.getStatus());

    return confirmed;
  }

  /**
   * Refund a payment
   */
  public Refund refundPayment(String paymentIntentId, Long amount, String reason)
      throws StripeException {

    RefundCreateParams.Builder paramsBuilder = RefundCreateParams.builder()
        .setPaymentIntent(paymentIntentId);

    if (amount != null && amount > 0) {
      paramsBuilder.setAmount(amount);
    }

    if (reason != null && !reason.isEmpty()) {
      paramsBuilder.setReason(RefundCreateParams.Reason.valueOf(reason.toUpperCase()));
    }

    Refund refund = Refund.create(paramsBuilder.build());
    log.info("Created Refund: {} for PaymentIntent: {}", refund.getId(), paymentIntentId);

    return refund;
  }

  /**
   * Get payment status
   */
  public PaymentIntent getPaymentStatus(String paymentIntentId) throws StripeException {
    PaymentIntent paymentIntent = PaymentIntent.retrieve(paymentIntentId);
    log.debug("Retrieved PaymentIntent: {} with status: {}", paymentIntent.getId(), paymentIntent.getStatus());
    return paymentIntent;
  }
}

