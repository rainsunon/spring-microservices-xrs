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

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

  private final StripePaymentService stripePaymentService;
  private final IdempotencyService idempotencyService;

  public PaymentController(StripePaymentService stripePaymentService,
                          IdempotencyService idempotencyService) {
    this.stripePaymentService = stripePaymentService;
    this.idempotencyService = idempotencyService;
  }

  @PostMapping("/intent")
  @Idempotent
  public ResponseEntity<?> createPaymentIntent(@RequestBody PaymentIntentRequest request,
                                                HttpServletRequest httpRequest) {
    try {
      String idempotencyKey = (String) httpRequest.getAttribute("idempotencyKey");

      PaymentIntent paymentIntent = stripePaymentService.createPaymentIntent(
          request.getAccountId(),
          request.getAmount(),
          request.getCurrency(),
          request.getDescription(),
          request.getMetadata() != null ? request.getMetadata() : new HashMap<>()
      );

      Map<String, Object> response = new HashMap<>();
      response.put("paymentIntentId", paymentIntent.getId());
      response.put("clientSecret", paymentIntent.getClientSecret());
      response.put("status", paymentIntent.getStatus());

      // Store response for idempotency
      if (idempotencyKey != null) {
        idempotencyService.storeResponse(idempotencyKey, response);
        idempotencyService.releaseLock(idempotencyKey);
      }

      return ResponseEntity.ok(response);
    } catch (StripeException e) {
      String idempotencyKey = (String) httpRequest.getAttribute("idempotencyKey");
      if (idempotencyKey != null) {
        idempotencyService.releaseLock(idempotencyKey);
      }
      return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
  }

  @GetMapping("/status/{paymentIntentId}")
  @Cacheable(value = "paymentStatus", key = "#paymentIntentId")
  public ResponseEntity<?> getPaymentStatus(@PathVariable String paymentIntentId) {
    try {
      PaymentIntent paymentIntent = stripePaymentService.getPaymentStatus(paymentIntentId);

      Map<String, Object> response = new HashMap<>();
      response.put("paymentIntentId", paymentIntent.getId());
      response.put("status", paymentIntent.getStatus());
      response.put("amount", paymentIntent.getAmount());
      response.put("currency", paymentIntent.getCurrency());

      return ResponseEntity.ok(response);
    } catch (StripeException e) {
      return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }
  }

  // DTO classes
  public static class PaymentIntentRequest {
    private String accountId;
    private Long amount;
    private String currency;
    private String description;
    private Map<String, String> metadata;

    // Getters and setters
    public String getAccountId() { return accountId; }
    public void setAccountId(String accountId) { this.accountId = accountId; }
    public Long getAmount() { return amount; }
    public void setAmount(Long amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Map<String, String> getMetadata() { return metadata; }
    public void setMetadata(Map<String, String> metadata) { this.metadata = metadata; }
  }
}
