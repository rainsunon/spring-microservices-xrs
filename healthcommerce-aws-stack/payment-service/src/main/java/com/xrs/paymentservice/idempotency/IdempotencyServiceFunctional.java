package com.xrs.paymentservice.idempotency;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Functional Programming implementation of IdempotencyService
 * Uses functional interfaces, Optional, and lambda expressions
 */
@Service
public class IdempotencyService {

  private static final String IDEMPOTENCY_KEY_PREFIX = "idempotency:";
  private static final String LOCK_SUFFIX = "lock:";
  private static final Duration DEFAULT_TTL = Duration.ofHours(24);
  private static final Duration LOCK_TTL = Duration.ofMinutes(5);

  private final RedisTemplate<String, Object> redisTemplate;

  // Functional predicates
  private final Predicate<String> isValidKey = key -> key != null && !key.isEmpty();
  private final Predicate<Boolean> isLockAcquired = acquired -> Boolean.TRUE.equals(acquired);

  // Functional mappers
  private final Function<String, String> toRedisKey = key -> IDEMPOTENCY_KEY_PREFIX + key;
  private final Function<String, String> toLockKey = key -> IDEMPOTENCY_KEY_PREFIX + LOCK_SUFFIX + key;

  public IdempotencyService(RedisTemplate<String, Object> redisTemplate) {
    this.redisTemplate = redisTemplate;
  }

  /**
   * Check if a request with this idempotency key has been processed
   * Functional approach: uses Optional and predicate
   */
  public boolean isRequestProcessed(String idempotencyKey) {
    return Optional.ofNullable(idempotencyKey)
        .filter(isValidKey)
        .map(toRedisKey)
        .map(key -> redisTemplate.hasKey(key))
        .filter(exists -> Boolean.TRUE.equals(exists))
        .isPresent();
  }

  /**
   * Store the response for an idempotency key
   * Functional approach: uses Optional and side effects
   */
  public void storeResponse(String idempotencyKey, Object response) {
    Optional.ofNullable(idempotencyKey)
        .filter(isValidKey)
        .ifPresent(key ->
            redisTemplate.opsForValue()
                .set(toRedisKey.apply(key), response, DEFAULT_TTL.toSeconds(), TimeUnit.SECONDS)
        );
  }

  /**
   * Retrieve the stored response for an idempotency key
   * Functional approach: uses Optional and type-safe retrieval
   */
  @SuppressWarnings("unchecked")
  public <T> Optional<T> getStoredResponse(String idempotencyKey, Class<T> responseType) {
    return Optional.ofNullable(idempotencyKey)
        .filter(isValidKey)
        .map(toRedisKey)
        .map(key -> redisTemplate.opsForValue().get(key))
        .filter(responseType::isInstance)
        .map(response -> (T) response);
  }

  /**
   * Generate a new idempotency key
   * Pure function: no side effects
   */
  public String generateIdempotencyKey() {
    return UUID.randomUUID().toString();
  }

  /**
   * Try to acquire a lock for processing a request
   * Functional approach: uses Optional and composition
   */
  public boolean tryAcquireLock(String idempotencyKey) {
    return Optional.ofNullable(idempotencyKey)
        .filter(isValidKey)
        .map(toLockKey)
        .map(lockKey -> redisTemplate.opsForValue()
            .setIfAbsent(lockKey, "processing", LOCK_TTL))
        .filter(isLockAcquired)
        .isPresent();
  }

  /**
   * Release the processing lock
   * Functional approach: uses Optional for side effects
   */
  public void releaseLock(String idempotencyKey) {
    Optional.ofNullable(idempotencyKey)
        .filter(isValidKey)
        .map(toLockKey)
        .ifPresent(redisTemplate::delete);
  }

  /**
   * Process with idempotency guarantees
   * Higher-order function: accepts a supplier and executes it atomically
   */
  public <T> T processWithIdempotency(String idempotencyKey,
                                      Supplier<T> operation,
                                      Class<T> responseType) {
    // Try to get cached response
    Optional<T> cachedResponse = getStoredResponse(idempotencyKey, responseType);
    if (cachedResponse.isPresent()) {
      return cachedResponse.get();
    }

    // Try to acquire lock
    if (!tryAcquireLock(idempotencyKey)) {
      throw new RuntimeException("Request is already being processed");
    }

    try {
      // Execute operation
      T result = operation.get();
      // Store result
      storeResponse(idempotencyKey, result);
      return result;
    } finally {
      releaseLock(idempotencyKey);
    }
  }

  /**
   * Chain operations with error handling
   * Functional composition pattern
   */
  public <T, R> Optional<R> chainOperations(String idempotencyKey,
                                             Function<String, T> firstOp,
                                             Function<T, R> secondOp,
                                             Class<R> responseType) {
    return Optional.ofNullable(idempotencyKey)
        .filter(isValidKey)
        .flatMap(key -> Optional.ofNullable(firstOp.apply(key))
            .map(secondOp));
  }

  /**
   * Execute operation with logging side effect
   * Functional approach with composition
   */
  public <T> Optional<T> executeWithSideEffect(String idempotencyKey,
                                                Supplier<T> operation,
                                                java.util.function.Consumer<T> sideEffect) {
    return Optional.ofNullable(idempotencyKey)
        .filter(isValidKey)
        .flatMap(key -> Optional.ofNullable(operation.get())
            .peek(sideEffect));
  }
}

