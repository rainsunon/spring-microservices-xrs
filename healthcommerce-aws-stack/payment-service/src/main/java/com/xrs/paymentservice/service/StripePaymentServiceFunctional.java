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
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Functional Programming implementation of StripePaymentService
 * Uses functional composition, streams, and lambda expressions
 */
@Service
public class StripePaymentServiceFunctional {

  private static final Logger log = LoggerFactory.getLogger(StripePaymentServiceFunctional.class);

  // Functional interface for payment operation
  @FunctionalInterface
  interface PaymentOperation<T> {
    T execute() throws StripeException;
  }

  // Functional mappers and consumers
  private final Function<Map<String, String>, Map<String, String>> enrichMetadata =
    metadata -> {
      Map<String, String> enriched = new HashMap<>(metadata);
      return enriched;
    };

  private final Consumer<PaymentIntent> logIntentCreated =
    intent -> log.info("Created PaymentIntent: {} for account: {}",
                       intent.getId(), intent.getMetadata().get("account_id"));

  private final Consumer<PaymentIntent> logIntentConfirmed =
    intent -> log.info("Confirmed PaymentIntent: {} with status: {}",
                       intent.getId(), intent.getStatus());

  private final Consumer<Refund> logRefundCreated =
    refund -> log.info("Created Refund: {} with status: {}",
                       refund.getId(), refund.getStatus());

  /**
   * Execute payment operation with error handling
   * Higher-order function for consistent error handling
   */
  private <T> T executePaymentOperation(PaymentOperation<T> operation, String operationName)
      throws StripeException {
    try {
      return operation.execute();
    } catch (StripeException e) {
      log.error("Stripe error during {}: {}", operationName, e.getMessage(), e);
      throw e;
    }
  }

  /**
   * Create a PaymentIntent with Stripe
   * Functional approach: builder pattern + composition
   */
  public PaymentIntent createPaymentIntent(String accountId, Long amount, String currency,
                                            String description, Map<String, String> metadata)
      throws StripeException {

    return executePaymentOperation(
        () -> {
          Map<String, String> enriched = enrichMetadata.apply(metadata);
          enriched.put("account_id", accountId);

          PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
              .setAmount(amount)
              .setCurrency(currency)
              .setDescription(description)
              .putAllMetadata(enriched)
              .setAutomaticPaymentMethods(
                  PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                      .setEnabled(true)
                      .build()
              )
              .build();

          return PaymentIntent.create(params);
        },
        "createPaymentIntent"
    ).andThen(logIntentCreated).apply(
        executePaymentOperation(
            () -> PaymentIntent.create(PaymentIntentCreateParams.builder()
                .setAmount(amount)
                .setCurrency(currency)
                .setDescription(description)
                .putAllMetadata(enrichMetadata.apply(metadata))
                .setAutomaticPaymentMethods(
                    PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                        .setEnabled(true)
                        .build()
                )
                .build()),
            "createPaymentIntent"
        )
    );
  }

  /**
   * Alternative functional implementation without redundancy
   */
  public PaymentIntent createPaymentIntentFunctional(String accountId, Long amount,
                                                      String currency, String description,
                                                      Map<String, String> metadata)
      throws StripeException {

    Function<Map<String, String>, PaymentIntentCreateParams> buildParams = meta -> {
      Map<String, String> enriched = new HashMap<>(meta);
      enriched.put("account_id", accountId);

      return PaymentIntentCreateParams.builder()
          .setAmount(amount)
          .setCurrency(currency)
          .setDescription(description)
          .putAllMetadata(enriched)
          .setAutomaticPaymentMethods(
              PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                  .setEnabled(true)
                  .build()
          )
          .build();
    };

    PaymentIntent result = executePaymentOperation(
        () -> PaymentIntent.create(buildParams.apply(metadata)),
        "createPaymentIntent"
    );

    logIntentCreated.accept(result);
    return result;
  }

  /**
   * Confirm a PaymentIntent with payment method
   * Functional approach with Optional
   */
  public PaymentIntent confirmPayment(String paymentIntentId, String paymentMethodId)
      throws StripeException {

    return Optional.of(paymentIntentId)
        .map(this::safeRetrieveIntent)
        .map(intent -> executeConfirmation(intent, paymentMethodId))
        .peek(logIntentConfirmed)
        .orElseThrow(() -> new IllegalArgumentException("Payment intent not found"));
  }

  /**
   * Safe retrieve with exception handling
   */
  private PaymentIntent safeRetrieveIntent(String paymentIntentId) {
    try {
      return PaymentIntent.retrieve(paymentIntentId);
    } catch (StripeException e) {
      log.error("Failed to retrieve payment intent: {}", e.getMessage());
      throw new RuntimeException(e);
    }
  }

  /**
   * Execute confirmation safely
   */
  private PaymentIntent executeConfirmation(PaymentIntent intent, String paymentMethodId) {
    try {
      PaymentIntentConfirmParams params = PaymentIntentConfirmParams.builder()
          .setPaymentMethod(paymentMethodId)
          .build();
      return intent.confirm(params);
    } catch (StripeException e) {
      log.error("Failed to confirm payment: {}", e.getMessage());
      throw new RuntimeException(e);
    }
  }

  /**
   * Refund a payment
   * Functional approach with Optional composition
   */
  public Refund refundPayment(String paymentIntentId, Long amount, String reason)
      throws StripeException {

    Function<Void, RefundCreateParams> buildRefundParams = v -> {
      RefundCreateParams.Builder builder = RefundCreateParams.builder()
          .setPaymentIntent(paymentIntentId);

      Optional.ofNullable(amount)
          .filter(a -> a > 0)
          .ifPresent(builder::setAmount);

      Optional.ofNullable(reason)
          .filter(r -> !r.isEmpty())
          .ifPresent(r -> {
            try {
              builder.setReason(RefundCreateParams.Reason.valueOf(r.toUpperCase()));
            } catch (IllegalArgumentException e) {
              log.warn("Invalid refund reason: {}", r);
            }
          });

      return builder.build();
    };

    Refund result = executePaymentOperation(
        () -> Refund.create(buildRefundParams.apply(null)),
        "refundPayment"
    );

    logRefundCreated.accept(result);
    return result;
  }

  /**
   * Get payment status
   * Pure function with Optional
   */
  public Optional<PaymentIntent> getPaymentStatus(String paymentIntentId) {
    return Optional.ofNullable(paymentIntentId)
        .filter(id -> !id.isEmpty())
        .flatMap(id -> {
          try {
            return Optional.of(PaymentIntent.retrieve(id));
          } catch (StripeException e) {
            log.error("Failed to get payment status: {}", e.getMessage());
            return Optional.empty();
          }
        });
  }

  /**
   * Process multiple payment intents (stream example)
   * Functional approach with streams
   */
  public java.util.List<PaymentIntent> processPaymentIntents(
      java.util.List<String> paymentIntentIds) {

    return paymentIntentIds.stream()
        .map(this::safeRetrieveIntent)
        .filter(intent -> "requires_payment_method".equals(intent.getStatus()))
        .toList();
  }
}

