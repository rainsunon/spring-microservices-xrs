package com.xrs.billingservice.client;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.springframework.stereotype.Service;
import payment.*;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

@Service
public class PaymentServiceClient {

  private static final Logger log = LoggerFactory.getLogger(PaymentServiceClient.class);

  @GrpcClient("payment-service")
  private PaymentServiceGrpc.PaymentServiceBlockingStub paymentServiceStub;

  /**
   * Create a payment intent for billing
   */
  public PaymentIntentResponse createPaymentIntent(String accountId, Long amount,
                                                     String currency, String description) {
    log.info("Creating payment intent for account: {} with amount: {}", accountId, amount);

    Map<String, String> metadata = new HashMap<>();
    metadata.put("billing_account_id", accountId);
    metadata.put("service", "billing");

    PaymentIntentRequest request = PaymentIntentRequest.newBuilder()
        .setAccountId(accountId)
        .setAmount(amount)
        .setCurrency(currency)
        .setDescription(description)
        .putAllMetadata(metadata)
        .build();

    try {
      PaymentIntentResponse response = paymentServiceStub.createPaymentIntent(request);
      log.info("Payment intent created successfully: {}", response.getPaymentIntentId());
      return response;
    } catch (Exception e) {
      log.error("Failed to create payment intent: {}", e.getMessage(), e);
      throw new RuntimeException("Failed to create payment intent", e);
    }
  }

  /**
   * Confirm a payment
   */
  public ConfirmPaymentResponse confirmPayment(String paymentIntentId, String paymentMethodId) {
    log.info("Confirming payment for intent: {}", paymentIntentId);

    ConfirmPaymentRequest request = ConfirmPaymentRequest.newBuilder()
        .setPaymentIntentId(paymentIntentId)
        .setPaymentMethodId(paymentMethodId)
        .build();

    try {
      ConfirmPaymentResponse response = paymentServiceStub.confirmPayment(request);
      log.info("Payment confirmed successfully: {}", response.getStatus());
      return response;
    } catch (Exception e) {
      log.error("Failed to confirm payment: {}", e.getMessage(), e);
      throw new RuntimeException("Failed to confirm payment", e);
    }
  }

  /**
   * Request a refund
   */
  public RefundResponse refundPayment(String paymentIntentId, Long amount, String reason) {
    log.info("Requesting refund for payment intent: {}", paymentIntentId);

    RefundRequest request = RefundRequest.newBuilder()
        .setPaymentIntentId(paymentIntentId)
        .setAmount(amount)
        .setReason(reason)
        .build();

    try {
      RefundResponse response = paymentServiceStub.refundPayment(request);
      log.info("Refund processed successfully: {}", response.getRefundId());
      return response;
    } catch (Exception e) {
      log.error("Failed to process refund: {}", e.getMessage(), e);
      throw new RuntimeException("Failed to process refund", e);
    }
  }

  /**
   * Get payment status
   */
  public PaymentStatusResponse getPaymentStatus(String paymentIntentId) {
    log.info("Getting payment status for intent: {}", paymentIntentId);

    PaymentStatusRequest request = PaymentStatusRequest.newBuilder()
        .setPaymentIntentId(paymentIntentId)
        .build();

    try {
      PaymentStatusResponse response = paymentServiceStub.getPaymentStatus(request);
      log.info("Payment status retrieved: {}", response.getStatus());
      return response;
    } catch (Exception e) {
      log.error("Failed to get payment status: {}", e.getMessage(), e);
      throw new RuntimeException("Failed to get payment status", e);
    }
  }
}

