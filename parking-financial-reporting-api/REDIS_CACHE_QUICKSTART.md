# Redis Cache Quick Start Guide

## Overview
Redis caching has been successfully integrated into both `reporting-api` and `reporting-worker` modules.

## What's Cached

### reporting-api
- **ReportJobService.getJob()** → Caches job details by `{tenantId}:{jobId}`
  - TTL: 15 seconds (configurable via `CACHE_TTL_REPORT_JOB_SECONDS`)
  - Use Case: Reduces database hits on repeated job status polls

### reporting-worker
- **CheckpointService.load()** → Caches checkpoint state by `{tenantId}:{jobId}`
  - TTL: 5 seconds (configurable via `CACHE_TTL_CHECKPOINT_SECONDS`)
  - Use Case: Reduces database hits during long-running exports

## Running Locally

### Start Redis (Docker)
```bash
docker run -d --name redis -p 6379:6379 redis:7-alpine
```

### Start with Custom Redis Host (optional)
```bash
export REDIS_HOST=my-redis-host.com
export REDIS_PORT=6379
./gradlew bootRun
```

### Stop Redis
```bash
docker stop redis && docker rm redis
```

## Production Deployment

### Environment Variables to Set
```bash
# Redis connection
export REDIS_HOST=your-redis-cluster-endpoint
export REDIS_PORT=6379

# Cache TTL (optional, defaults shown)
export CACHE_TTL_REPORT_JOB_SECONDS=15
export CACHE_TTL_CHECKPOINT_SECONDS=5
```

### AWS ElastiCache Example
```bash
export REDIS_HOST=my-redis.abc123.ng.0001.use1.cache.amazonaws.com
export REDIS_PORT=6379
```

## Monitoring & Debugging

### Check Cache Hit Rates
```bash
# Connect to Redis
redis-cli

# Monitor commands in real-time
> MONITOR

# View all keys with prefix
> KEYS reporting-api::*
> KEYS reporting-worker::*

# Check key TTL
> TTL reporting-api::tenant123:job456
```

### Verify Cache is Working
1. Make first request to API (miss, will query DB)
2. Make same request within TTL (hit, from cache)
3. After TTL expires, next request will miss and query DB again

Example:
```bash
# First call - DB hit
curl http://localhost:8087/v1/reports/my-job-id

# Wait 1 second, second call - Cache hit (within 15s TTL)
curl http://localhost:8087/v1/reports/my-job-id

# After 15 seconds, next call - DB hit again
sleep 15
curl http://localhost:8087/v1/reports/my-job-id
```

## Troubleshooting

### "Connection refused" error
- Verify Redis is running: `docker ps`
- Check Redis host/port configuration
- Ensure firewall allows connection

### Cache not working
- Check logs for "Caching disabled" warnings
- Verify `@EnableCaching` is active (check config class initialization)
- Confirm Redis serialization working: `redis-cli` → `KEYS *` should show keys

### Cache invalidation issues
- WriteOperations (saveProgress, requestCancel, clear) should evict automatically
- If stale data appears, manually clear: `redis-cli FLUSHALL`

## Performance Tips

1. **Optimize TTLs**: Shorter TTL = fresher data but more cache misses
   - Job polling: 10-30 seconds
   - Checkpoints: 2-10 seconds based on export speed

2. **Monitor Memory**: Set Redis `maxmemory` policy
   - Recommended: `allkeys-lru` for automatic eviction

3. **Connection Pooling**: Configured automatically by Spring Data Redis

## Cache Namespace Prefixes

Prevents key collisions in shared Redis instances:
- `reporting-api::` - all API cache keys
- `reporting-worker::` - all worker cache keys

## Disabling Cache (if needed)

Set in `application.yml` or environment:
```yaml
spring:
  cache:
    type: none
```

Or use environment variable:
```bash
export SPRING_CACHE_TYPE=none
```

## Related Files

- Configuration: See `RedisCacheConfig.java` in each module
- Settings: See `application.yml` in each module
- Implementation: See `@Cacheable` and `@CacheEvict` annotations in services
- Documentation: `REDIS_CACHE_IMPLEMENTATION.md`

