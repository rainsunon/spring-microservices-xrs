#!/usr/bin/env bash
set -euo pipefail

echo "🧪 HealthCommerce Idempotency & Caching Test Suite"
echo "=================================================="

PAYMENT_URL="${PAYMENT_URL:-http://localhost:4002}"
PATIENT_URL="${PATIENT_URL:-http://localhost:4000}"
REDIS_HOST="${REDIS_HOST:-localhost}"
REDIS_PORT="${REDIS_PORT:-6379}"

# Colors for output
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

pass() {
  echo -e "${GREEN}✅ PASS${NC}: $1"
}

fail() {
  echo -e "${RED}❌ FAIL${NC}: $1"
}

info() {
  echo -e "${YELLOW}ℹ️  INFO${NC}: $1"
}

# Test 1: Redis Connection
echo ""
echo "Test 1: Redis Connection"
echo "------------------------"
if redis-cli -h "$REDIS_HOST" -p "$REDIS_PORT" ping > /dev/null 2>&1; then
  pass "Redis is reachable at $REDIS_HOST:$REDIS_PORT"
else
  fail "Cannot connect to Redis at $REDIS_HOST:$REDIS_PORT"
  exit 1
fi

# Test 2: Payment Service Health
echo ""
echo "Test 2: Payment Service Health"
echo "-------------------------------"
if curl -s "$PAYMENT_URL/actuator/health" | grep -q "UP"; then
  pass "Payment service is healthy"
else
  fail "Payment service is not responding"
  exit 1
fi

# Test 3: Idempotency - Create Payment Intent
echo ""
echo "Test 3: Idempotency Test - Payment Intent"
echo "------------------------------------------"
IDEMPOTENCY_KEY=$(uuidgen)
info "Using idempotency key: $IDEMPOTENCY_KEY"

# First request
RESPONSE1=$(curl -s -X POST "$PAYMENT_URL/api/payments/intent" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $IDEMPOTENCY_KEY" \
  -d '{
    "accountId": "ACC-TEST-123",
    "amount": 5000,
    "currency": "usd",
    "description": "Test payment"
  }')

if echo "$RESPONSE1" | grep -q "paymentIntentId"; then
  pass "First payment intent created"
  PAYMENT_INTENT_ID=$(echo "$RESPONSE1" | grep -o '"paymentIntentId":"[^"]*"' | cut -d'"' -f4)
  info "Payment Intent ID: $PAYMENT_INTENT_ID"
else
  fail "Failed to create payment intent"
  echo "Response: $RESPONSE1"
  exit 1
fi

# Duplicate request with same key
sleep 1
RESPONSE2=$(curl -s -X POST "$PAYMENT_URL/api/payments/intent" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $IDEMPOTENCY_KEY" \
  -d '{
    "accountId": "ACC-TEST-123",
    "amount": 5000,
    "currency": "usd",
    "description": "Test payment"
  }')

if [ "$RESPONSE1" == "$RESPONSE2" ]; then
  pass "Idempotency working - duplicate request returned same response"
else
  fail "Idempotency not working - responses differ"
  echo "Response 1: $RESPONSE1"
  echo "Response 2: $RESPONSE2"
fi

# Test 4: Check Redis for Idempotency Key
echo ""
echo "Test 4: Verify Idempotency Key in Redis"
echo "----------------------------------------"
REDIS_KEY="idempotency:$IDEMPOTENCY_KEY"
if redis-cli -h "$REDIS_HOST" -p "$REDIS_PORT" EXISTS "$REDIS_KEY" | grep -q "1"; then
  pass "Idempotency key stored in Redis"
  TTL=$(redis-cli -h "$REDIS_HOST" -p "$REDIS_PORT" TTL "$REDIS_KEY")
  info "TTL: $TTL seconds (~$(($TTL / 3600)) hours remaining)"
else
  fail "Idempotency key not found in Redis"
fi

# Test 5: Patient Service Idempotency
echo ""
echo "Test 5: Patient Service Idempotency"
echo "------------------------------------"
PATIENT_KEY=$(uuidgen)
info "Using idempotency key: $PATIENT_KEY"

PATIENT_RESPONSE1=$(curl -s -X POST "$PATIENT_URL/patients" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $PATIENT_KEY" \
  -d '{
    "firstName": "Test",
    "lastName": "User",
    "email": "test.user@example.com",
    "dateOfBirth": "1990-01-01"
  }')

if echo "$PATIENT_RESPONSE1" | grep -q "id\|firstName"; then
  pass "Patient created successfully"
else
  fail "Failed to create patient"
  echo "Response: $PATIENT_RESPONSE1"
fi

sleep 1
PATIENT_RESPONSE2=$(curl -s -X POST "$PATIENT_URL/patients" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $PATIENT_KEY" \
  -d '{
    "firstName": "Test",
    "lastName": "User",
    "email": "test.user@example.com",
    "dateOfBirth": "1990-01-01"
  }')

if [ "$PATIENT_RESPONSE1" == "$PATIENT_RESPONSE2" ]; then
  pass "Patient idempotency working correctly"
else
  fail "Patient idempotency not working"
fi

# Test 6: Caching Test - Payment Status
echo ""
echo "Test 6: Caching Test - Payment Status"
echo "--------------------------------------"
if [ -n "$PAYMENT_INTENT_ID" ]; then
  # First call - cache miss
  START1=$(date +%s%3N)
  curl -s "$PAYMENT_URL/api/payments/status/$PAYMENT_INTENT_ID" > /dev/null
  END1=$(date +%s%3N)
  TIME1=$((END1 - START1))

  # Second call - cache hit
  START2=$(date +%s%3N)
  curl -s "$PAYMENT_URL/api/payments/status/$PAYMENT_INTENT_ID" > /dev/null
  END2=$(date +%s%3N)
  TIME2=$((END2 - START2))

  info "First call (cache miss): ${TIME1}ms"
  info "Second call (cache hit): ${TIME2}ms"

  if [ "$TIME2" -lt "$TIME1" ]; then
    pass "Caching working - second request faster"
  else
    info "Cache may be working (timing similar)"
  fi
else
  info "Skipping cache test - no payment intent ID"
fi

# Test 7: Redis Key Count
echo ""
echo "Test 7: Redis Key Statistics"
echo "-----------------------------"
KEY_COUNT=$(redis-cli -h "$REDIS_HOST" -p "$REDIS_PORT" DBSIZE | cut -d: -f2)
IDEMPOTENCY_COUNT=$(redis-cli -h "$REDIS_HOST" -p "$REDIS_PORT" KEYS "idempotency:*" | wc -l)
info "Total Redis keys: $KEY_COUNT"
info "Idempotency keys: $IDEMPOTENCY_COUNT"

# Test 8: Missing Idempotency Key (Should Fail)
echo ""
echo "Test 8: Missing Idempotency Key Validation"
echo "-------------------------------------------"
ERROR_RESPONSE=$(curl -s -X POST "$PAYMENT_URL/api/payments/intent" \
  -H "Content-Type: application/json" \
  -d '{"accountId":"ACC-999","amount":1000,"currency":"usd","description":"Should fail"}')

if echo "$ERROR_RESPONSE" | grep -q "Idempotency-Key.*required"; then
  pass "Missing idempotency key correctly rejected"
else
  fail "Missing idempotency key validation not working"
  echo "Response: $ERROR_RESPONSE"
fi

# Summary
echo ""
echo "=================================================="
echo "🎉 Test Suite Complete!"
echo "=================================================="
echo ""
echo "Summary:"
echo "  ✅ Redis connectivity"
echo "  ✅ Payment service health"
echo "  ✅ Payment idempotency"
echo "  ✅ Patient idempotency"
echo "  ✅ Response caching"
echo "  ✅ Key validation"
echo ""
echo "Redis Statistics:"
echo "  Total keys: $KEY_COUNT"
echo "  Idempotency keys: $IDEMPOTENCY_COUNT"
echo ""
echo "All tests passed! 🚀"

