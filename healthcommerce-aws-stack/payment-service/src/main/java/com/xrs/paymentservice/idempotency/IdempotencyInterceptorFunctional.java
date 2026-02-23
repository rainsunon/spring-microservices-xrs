package com.xrs.paymentservice.idempotency;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.function.BiConsumer;

/**
 * Functional Programming implementation of IdempotencyInterceptor
 * Uses Optional, Predicates, and functional composition
 */
@Component
public class IdempotencyInterceptorFunctional implements HandlerInterceptor {

  private static final Logger log = LoggerFactory.getLogger(IdempotencyInterceptorFunctional.class);
  private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

  private final IdempotencyService idempotencyService;
  private final ObjectMapper objectMapper;

  // Functional predicates
  private final Predicate<String> isPostRequest = method -> "POST".equalsIgnoreCase(method);
  private final Predicate<Object> isHandlerMethod = handler -> handler instanceof HandlerMethod;
  private final Predicate<HandlerMethod> hasIdempotentAnnotation =
    handler -> handler.getMethodAnnotation(Idempotent.class) != null;
  private final Predicate<String> isValidIdempotencyKey =
    key -> key != null && !key.isEmpty();

  // Functional response writers
  private final BiConsumer<HttpServletResponse, ErrorResponse> writeErrorResponse =
    (response, error) -> {
      try {
        response.setContentType("application/json");
        response.getWriter().write(objectMapper.writeValueAsString(error));
      } catch (Exception e) {
        log.error("Failed to write error response", e);
      }
    };

  public IdempotencyInterceptorFunctional(IdempotencyService idempotencyService,
                                          ObjectMapper objectMapper) {
    this.idempotencyService = idempotencyService;
    this.objectMapper = objectMapper;
  }

  record ErrorResponse(String error) {}

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
                          Object handler) throws Exception {

    // Chain of functional checks
    return Optional.of(request.getMethod())
        .filter(isPostRequest)
        .map(v -> handler)
        .filter(isHandlerMethod)
        .map(HandlerMethod.class::cast)
        .filter(hasIdempotentAnnotation)
        .flatMap(h -> processIdempotency(request, response))
        .orElse(true);
  }

  /**
   * Process idempotency check
   * Functional composition of checks and side effects
   */
  private Optional<Boolean> processIdempotency(HttpServletRequest request,
                                               HttpServletResponse response) {
    return Optional.ofNullable(request.getHeader(IDEMPOTENCY_KEY_HEADER))
        .filter(isValidIdempotencyKey)
        .flatMap(key -> checkIdempotencyKey(key, request, response))
        .or(() -> {
          // Missing idempotency key
          response.setStatus(HttpStatus.BAD_REQUEST.value());
          writeErrorResponse.accept(response,
              new ErrorResponse("Idempotency-Key header is required for this endpoint"));
          return Optional.of(false);
        });
  }

  /**
   * Check if request is already processed or being processed
   * Returns empty Optional to continue processing, or Optional.of(false) to stop
   */
  private Optional<Boolean> checkIdempotencyKey(String idempotencyKey,
                                               HttpServletRequest request,
                                               HttpServletResponse response) {
    // Check if already processed
    if (idempotencyService.isRequestProcessed(idempotencyKey)) {
      return handleAlreadyProcessed(idempotencyKey, response);
    }

    // Try to acquire lock
    if (!idempotencyService.tryAcquireLock(idempotencyKey)) {
      return handleAlreadyBeingProcessed(response);
    }

    // Store key for later use
    request.setAttribute("idempotencyKey", idempotencyKey);
    return Optional.of(true); // Continue processing
  }

  /**
   * Handle case where request is already processed
   * Functional approach: retrieve and return cached response
   */
  private Optional<Boolean> handleAlreadyProcessed(String idempotencyKey,
                                                   HttpServletResponse response) {
    return idempotencyService.getStoredResponse(idempotencyKey, Object.class)
        .map(storedResponse -> {
          try {
            log.info("Request already processed with idempotency key: {}", idempotencyKey);
            response.setStatus(HttpStatus.OK.value());
            response.setContentType("application/json");
            response.getWriter().write(objectMapper.writeValueAsString(storedResponse));
            return false; // Don't continue processing
          } catch (Exception e) {
            log.error("Failed to write cached response", e);
            return true; // Try again
          }
        });
  }

  /**
   * Handle case where request is being processed
   */
  private Optional<Boolean> handleAlreadyBeingProcessed(HttpServletResponse response) {
    return Optional.of(false).map(v -> {
      log.warn("Request is already being processed");
      response.setStatus(HttpStatus.CONFLICT.value());
      writeErrorResponse.accept(response,
          new ErrorResponse("Request is already being processed"));
      return false;
    });
  }
}

