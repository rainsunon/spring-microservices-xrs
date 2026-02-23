package com.xrs.billingservice.grpc;

import billing.BillingRequest;
import billing.BillingResponse;
import billing.BillingServiceGrpc.BillingServiceImplBase;
import com.xrs.billingservice.client.PaymentServiceClient;
import io.grpc.stub.StreamObserver;
import net.devh.boot.grpc.server.service.GrpcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import payment.PaymentIntentResponse;

@GrpcService
public class BillingGrpcService extends BillingServiceImplBase {

  private static final Logger log = LoggerFactory.getLogger(BillingGrpcService.class);
  private final PaymentServiceClient paymentServiceClient;

  public BillingGrpcService(PaymentServiceClient paymentServiceClient) {
    this.paymentServiceClient = paymentServiceClient;
  }

  @Override
  public void createBillingAccount(BillingRequest billingRequest,
      StreamObserver<BillingResponse> responseObserver) {

      log.info("createBillingAccount request received {}", billingRequest.toString());

      try {
        // Business logic - e.g save to database, perform calculations etc
        String accountId = "ACC-" + System.currentTimeMillis();

        // Create a payment intent via payment service for initial setup
        // Amount is 0 for account creation, actual charges will be separate
        PaymentIntentResponse paymentIntent = paymentServiceClient.createPaymentIntent(
            accountId,
            0L, // Initial account creation - no charge
            "usd",
            "Billing account creation for patient: " + billingRequest.getPatientId()
        );

        log.info("Payment intent created for billing account: {} with payment_intent_id: {}",
                 accountId, paymentIntent.getPaymentIntentId());

        BillingResponse response = BillingResponse.newBuilder()
            .setAccountId(accountId)
            .setStatus("ACTIVE")
            .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();

      } catch (Exception e) {
        log.error("Error creating billing account: {}", e.getMessage(), e);
        responseObserver.onError(e);
      }
  }
}
