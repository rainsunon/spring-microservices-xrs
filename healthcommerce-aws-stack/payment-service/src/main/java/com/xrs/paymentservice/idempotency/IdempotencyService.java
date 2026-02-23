package com.xrs.paymentservice.idempotency;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
public class IdempotencyService {

  private static final String IDEMPOTENCY_KEY_PREFIX = "idempotency:";
  private static final Duration DEFAULT_TTL = Duration.ofHours(24);

  private final RedisTemplate<String, Object> redisTemplate;

  public IdempotencyService(RedisTemplate<String, Object> redisTemplate) {
    this.redisTemplate = redisTemplate;
  }

  /**
   * Check if a request with this idempotency key has been processed
   */
  public boolean isRequestProcessed(String idempotencyKey) {
    if (idempotencyKey == null || idempotencyKey.isEmpty()) {
      return false;
    }
    String key = IDEMPOTENCY_KEY_PREFIX + idempotencyKey;
    return Boolean.TRUE.equals(redisTemplate.hasKey(key));
  }

  /**
   * Store the response for an idempotency key
   */
  public void storeResponse(String idempotencyKey, Object response) {
    if (idempotencyKey == null || idempotencyKey.isEmpty()) {
      return;
    }
    String key = IDEMPOTENCY_KEY_PREFIX + idempotencyKey;
    redisTemplate.opsForValue().set(key, response, DEFAULT_TTL.toSeconds(), TimeUnit.SECONDS);
  }

  /**
   * Retrieve the stored response for an idempotency key
   */
  @SuppressWarnings("unchecked")
  public <T> T getStoredResponse(String idempotencyKey, Class<T> responseType) {
    if (idempotencyKey == null || idempotencyKey.isEmpty()) {
      return null;
    }
    String key = IDEMPOTENCY_KEY_PREFIX + idempotencyKey;
    Object response = redisTemplate.opsForValue().get(key);
    if (response != null && responseType.isInstance(response)) {
      return (T) response;
    }
    return null;
  }

  /**
   * Generate a new idempotency key
   */
  public String generateIdempotencyKey() {
    return UUID.randomUUID().toString();
  }

  /**
   * Try to acquire a lock for processing a request
   * Returns true if lock acquired, false if already being processed
   */
  public boolean tryAcquireLock(String idempotencyKey) {
    if (idempotencyKey == null || idempotencyKey.isEmpty()) {
      return true; // No idempotency key, allow processing
    }
    String lockKey = IDEMPOTENCY_KEY_PREFIX + "lock:" + idempotencyKey;
    Boolean acquired = redisTemplate.opsForValue().setIfAbsent(
        lockKey,
        "processing",
        Duration.ofMinutes(5)
    );
    return Boolean.TRUE.equals(acquired);
  }

  /**
   * Release the processing lock
   */
  public void releaseLock(String idempotencyKey) {
    if (idempotencyKey == null || idempotencyKey.isEmpty()) {
      return;
    }
    String lockKey = IDEMPOTENCY_KEY_PREFIX + "lock:" + idempotencyKey;
    redisTemplate.delete(lockKey);
  }
}

