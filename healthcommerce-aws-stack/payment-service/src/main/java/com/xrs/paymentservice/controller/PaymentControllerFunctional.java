package com.xrs.paymentservice.controller;

import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.xrs.paymentservice.idempotency.Idempotent;
import com.xrs.paymentservice.idempotency.IdempotencyService;
import com.xrs.paymentservice.service.StripePaymentService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Consumer;

/**
 * Functional Programming implementation of PaymentController
 * Uses Optional, Streams, and functional composition
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentControllerFunctional {

  private final StripePaymentService stripePaymentService;
  private final IdempotencyService idempotencyService;

  // Functional mappers
  private final Function<PaymentIntentRequest, Map<String, Object>> buildResponse =
    request -> Map.of(
      "status", "success",
      "message", "Payment intent created"
    );

  // Functional error handlers
  private final Function<StripeException, Map<String, Object>> handleStripeError =
    e -> Map.of("error", e.getMessage(), "type", "stripe_error");

  private final Function<Exception, Map<String, Object>> handleGenericError =
    e -> Map.of("error", e.getMessage(), "type", "internal_error");

  // Side effect consumers
  private final Consumer<String> releaseIdempotencyLock =
    key -> Optional.ofNullable(key)
        .ifPresent(idempotencyService::releaseLock);

  public PaymentControllerFunctional(StripePaymentService stripePaymentService,
                                     IdempotencyService idempotencyService) {
    this.stripePaymentService = stripePaymentService;
    this.idempotencyService = idempotencyService;
  }

  @PostMapping("/intent")
  @Idempotent
  public ResponseEntity<?> createPaymentIntent(@RequestBody PaymentIntentRequest request,
                                                HttpServletRequest httpRequest) {
    String idempotencyKey = (String) httpRequest.getAttribute("idempotencyKey");

    try {
      PaymentIntent intent = stripePaymentService.createPaymentIntent(
          request.getAccountId(),
          request.getAmount(),
          request.getCurrency(),
          request.getDescription(),
          request.getMetadata() != null ? request.getMetadata() : Map.of()
      );

      Map<String, Object> response = Optional.of(intent)
          .map(pi -> Map.<String, Object>of(
              "paymentIntentId", pi.getId(),
              "clientSecret", pi.getClientSecret(),
              "status", pi.getStatus()
          ))
          .orElseThrow(() -> new IllegalStateException("Failed to create payment intent"));

      // Store for idempotency
      Optional.ofNullable(idempotencyKey)
          .ifPresent(key -> idempotencyService.storeResponse(key, response));

      return ResponseEntity.ok(response);
    } catch (StripeException e) {
      releaseIdempotencyLock.accept(idempotencyKey);
      return ResponseEntity.badRequest().body(handleStripeError.apply(e));
    } catch (Exception e) {
      releaseIdempotencyLock.accept(idempotencyKey);
      return ResponseEntity.internalServerError().body(handleGenericError.apply(e));
    }
  }

  @GetMapping("/status/{paymentIntentId}")
  @Cacheable(value = "paymentStatus", key = "#paymentIntentId")
  public ResponseEntity<Map<String, Object>> getPaymentStatus(@PathVariable String paymentIntentId) {
    return Optional.of(paymentIntentId)
        .flatMap(id -> {
          try {
            return Optional.of(stripePaymentService.getPaymentStatus(id));
          } catch (StripeException e) {
            return Optional.empty();
          }
        })
        .map(intent -> Map.of(
            "paymentIntentId", intent.getId(),
            STATUS, intent.getStatus(),
            "amount", intent.getAmount(),
            "currency", intent.getCurrency()
        ))
        .map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.notFound().build());
  }

  // DTO classes
  public static class PaymentIntentRequest {
    private String accountId;
    private Long amount;
    private String currency;
    private String description;
    private Map<String, String> metadata;

    // Getters only (setters handled by Spring framework)
    public String getAccountId() { return accountId; }
    public Long getAmount() { return amount; }
    public String getCurrency() { return currency; }
    public String getDescription() { return description; }
    public Map<String, String> getMetadata() { return metadata; }
  }
}

