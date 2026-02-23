package com.xrs.paymentservice.grpc;

import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.xrs.paymentservice.service.StripePaymentService;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import payment.*;

import java.util.HashMap;
import java.util.Map;

@GrpcService
public class PaymentGrpcService extends PaymentServiceGrpc.PaymentServiceImplBase {

  private static final Logger log = LoggerFactory.getLogger(PaymentGrpcService.class);
  private final StripePaymentService stripePaymentService;

  public PaymentGrpcService(StripePaymentService stripePaymentService) {
    this.stripePaymentService = stripePaymentService;
  }

  @Override
  public void createPaymentIntent(PaymentIntentRequest request,
                                   StreamObserver<PaymentIntentResponse> responseObserver) {
    log.info("createPaymentIntent request received for account: {}", request.getAccountId());

    try {
      Map<String, String> metadata = new HashMap<>(request.getMetadataMap());

      PaymentIntent paymentIntent = stripePaymentService.createPaymentIntent(
          request.getAccountId(),
          request.getAmount(),
          request.getCurrency(),
          request.getDescription(),
          metadata
      );

      PaymentIntentResponse response = PaymentIntentResponse.newBuilder()
          .setPaymentIntentId(paymentIntent.getId())
          .setClientSecret(paymentIntent.getClientSecret())
          .setStatus(paymentIntent.getStatus())
          .setMessage("Payment intent created successfully")
          .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (StripeException e) {
      log.error("Stripe error creating payment intent: {}", e.getMessage(), e);
      responseObserver.onError(Status.INTERNAL
          .withDescription("Failed to create payment intent: " + e.getMessage())
          .asRuntimeException());
    } catch (Exception e) {
      log.error("Unexpected error creating payment intent: {}", e.getMessage(), e);
      responseObserver.onError(Status.INTERNAL
          .withDescription("Unexpected error: " + e.getMessage())
          .asRuntimeException());
    }
  }

  @Override
  public void confirmPayment(ConfirmPaymentRequest request,
                             StreamObserver<ConfirmPaymentResponse> responseObserver) {
    log.info("confirmPayment request received for payment intent: {}", request.getPaymentIntentId());

    try {
      PaymentIntent paymentIntent = stripePaymentService.confirmPayment(
          request.getPaymentIntentId(),
          request.getPaymentMethodId()
      );

      ConfirmPaymentResponse response = ConfirmPaymentResponse.newBuilder()
          .setPaymentIntentId(paymentIntent.getId())
          .setStatus(paymentIntent.getStatus())
          .setMessage("Payment confirmed successfully")
          .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (StripeException e) {
      log.error("Stripe error confirming payment: {}", e.getMessage(), e);
      responseObserver.onError(Status.INTERNAL
          .withDescription("Failed to confirm payment: " + e.getMessage())
          .asRuntimeException());
    } catch (Exception e) {
      log.error("Unexpected error confirming payment: {}", e.getMessage(), e);
      responseObserver.onError(Status.INTERNAL
          .withDescription("Unexpected error: " + e.getMessage())
          .asRuntimeException());
    }
  }

  @Override
  public void refundPayment(RefundRequest request,
                           StreamObserver<RefundResponse> responseObserver) {
    log.info("refundPayment request received for payment intent: {}", request.getPaymentIntentId());

    try {
      Long amount = request.getAmount() > 0 ? request.getAmount() : null;

      Refund refund = stripePaymentService.refundPayment(
          request.getPaymentIntentId(),
          amount,
          request.getReason()
      );

      RefundResponse response = RefundResponse.newBuilder()
          .setRefundId(refund.getId())
          .setStatus(refund.getStatus())
          .setAmount(refund.getAmount())
          .setMessage("Refund processed successfully")
          .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (StripeException e) {
      log.error("Stripe error processing refund: {}", e.getMessage(), e);
      responseObserver.onError(Status.INTERNAL
          .withDescription("Failed to process refund: " + e.getMessage())
          .asRuntimeException());
    } catch (Exception e) {
      log.error("Unexpected error processing refund: {}", e.getMessage(), e);
      responseObserver.onError(Status.INTERNAL
          .withDescription("Unexpected error: " + e.getMessage())
          .asRuntimeException());
    }
  }

  @Override
  public void getPaymentStatus(PaymentStatusRequest request,
                               StreamObserver<PaymentStatusResponse> responseObserver) {
    log.info("getPaymentStatus request received for payment intent: {}", request.getPaymentIntentId());

    try {
      PaymentIntent paymentIntent = stripePaymentService.getPaymentStatus(
          request.getPaymentIntentId()
      );

      PaymentStatusResponse.Builder responseBuilder = PaymentStatusResponse.newBuilder()
          .setPaymentIntentId(paymentIntent.getId())
          .setStatus(paymentIntent.getStatus())
          .setAmount(paymentIntent.getAmount())
          .setCurrency(paymentIntent.getCurrency());

      if (paymentIntent.getMetadata() != null) {
        responseBuilder.putAllMetadata(paymentIntent.getMetadata());
      }

      responseObserver.onNext(responseBuilder.build());
      responseObserver.onCompleted();

    } catch (StripeException e) {
      log.error("Stripe error getting payment status: {}", e.getMessage(), e);
      responseObserver.onError(Status.INTERNAL
          .withDescription("Failed to get payment status: " + e.getMessage())
          .asRuntimeException());
    } catch (Exception e) {
      log.error("Unexpected error getting payment status: {}", e.getMessage(), e);
      responseObserver.onError(Status.INTERNAL
          .withDescription("Unexpected error: " + e.getMessage())
          .asRuntimeException());
    }
  }
}

