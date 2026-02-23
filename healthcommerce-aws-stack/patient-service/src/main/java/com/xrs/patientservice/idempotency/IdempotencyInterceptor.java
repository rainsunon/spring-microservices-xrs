package com.xrs.patientservice.idempotency;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class IdempotencyInterceptor implements HandlerInterceptor {

  private static final Logger log = LoggerFactory.getLogger(IdempotencyInterceptor.class);
  private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

  private final IdempotencyService idempotencyService;
  private final ObjectMapper objectMapper;

  public IdempotencyInterceptor(IdempotencyService idempotencyService, ObjectMapper objectMapper) {
    this.idempotencyService = idempotencyService;
    this.objectMapper = objectMapper;
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
    // Only check POST requests
    if (!"POST".equalsIgnoreCase(request.getMethod())) {
      return true;
    }

    // Check if handler has @Idempotent annotation
    if (!(handler instanceof HandlerMethod)) {
      return true;
    }

    HandlerMethod handlerMethod = (HandlerMethod) handler;
    Idempotent idempotentAnnotation = handlerMethod.getMethodAnnotation(Idempotent.class);

    if (idempotentAnnotation == null) {
      return true; // No idempotency required
    }

    String idempotencyKey = request.getHeader(IDEMPOTENCY_KEY_HEADER);

    if (idempotencyKey == null || idempotencyKey.isEmpty()) {
      response.setStatus(HttpStatus.BAD_REQUEST.value());
      response.setContentType("application/json");
      response.getWriter().write("{\"error\":\"Idempotency-Key header is required for this endpoint\"}");
      return false;
    }

    // Check if request already processed
    if (idempotencyService.isRequestProcessed(idempotencyKey)) {
      log.info("Request already processed with idempotency key: {}", idempotencyKey);

      Object storedResponse = idempotencyService.getStoredResponse(idempotencyKey, Object.class);
      if (storedResponse != null) {
        response.setStatus(HttpStatus.OK.value());
        response.setContentType("application/json");
        response.getWriter().write(objectMapper.writeValueAsString(storedResponse));
        return false; // Don't process again
      }
    }

    // Try to acquire lock for processing
    if (!idempotencyService.tryAcquireLock(idempotencyKey)) {
      log.warn("Request is already being processed with idempotency key: {}", idempotencyKey);
      response.setStatus(HttpStatus.CONFLICT.value());
      response.setContentType("application/json");
      response.getWriter().write("{\"error\":\"Request is already being processed\"}");
      return false;
    }

    // Store idempotency key in request attribute for later use
    request.setAttribute("idempotencyKey", idempotencyKey);

    return true;
  }
}

