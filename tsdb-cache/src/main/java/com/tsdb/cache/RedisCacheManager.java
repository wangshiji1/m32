package com.tsdb.cache;

import com.tsdb.common.model.UnifiedQueryResult;
import com.tsdb.common.utils.JsonUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.JedisPool;
import redis.clients.jedis.JedisPoolConfig;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class RedisCacheManager {

    private static final Logger logger = LoggerFactory.getLogger(RedisCacheManager.class);

    private static final String CACHE_PREFIX = "tsdb:cache:";
    private static final String METRIC_KEYS_PREFIX = "tsdb:metric:";

    private JedisPool jedisPool;
    private boolean enabled;
    private int defaultTtlSeconds;
    private final Map<String, UnifiedQueryResult> localCache;

    public RedisCacheManager() {
        this.enabled = false;
        this.defaultTtlSeconds = 300;
        this.localCache = new ConcurrentHashMap<>();
    }

    public RedisCacheManager(String host, int port) {
        this(host, port, null, 300);
    }

    public RedisCacheManager(String host, int port, String password, int defaultTtlSeconds) {
        this.defaultTtlSeconds = defaultTtlSeconds;
        this.localCache = new ConcurrentHashMap<>();

        try {
            JedisPoolConfig config = new JedisPoolConfig();
            config.setMaxTotal(32);
            config.setMaxIdle(8);
            config.setMinIdle(4);
            config.setTestOnBorrow(true);
            config.setTestOnReturn(true);
            config.setTestWhileIdle(true);
            config.setMinEvictableIdleTime(Duration.ofMinutes(1));
            config.setTimeBetweenEvictionRuns(Duration.ofSeconds(30));

            if (password != null && !password.isEmpty()) {
                this.jedisPool = new JedisPool(config, host, port, 2000, password);
            } else {
                this.jedisPool = new JedisPool(config, host, port, 2000);
            }

            this.enabled = true;
            logger.info("Redis cache initialized: {}:{}", host, port);
        } catch (Exception e) {
            logger.warn("Failed to initialize Redis cache: {}. Using local cache only.", e.getMessage());
            this.enabled = false;
        }
    }

    public void put(String key, UnifiedQueryResult result, int ttlSeconds) {
        if (key == null || result == null) {
            return;
        }

        String cacheKey = CACHE_PREFIX + key;
        String value = JsonUtils.toJson(result);

        if (result.getMetricName() != null) {
            String metricKey = METRIC_KEYS_PREFIX + result.getMetricName();
            try (Jedis jedis = getJedis()) {
                if (jedis != null) {
                    jedis.sadd(metricKey, cacheKey);
                    jedis.expire(metricKey, 3600);
                }
            } catch (Exception e) {
                logger.warn("Failed to update metric keys index: {}", e.getMessage());
            }
        }

        try (Jedis jedis = getJedis()) {
            if (jedis != null) {
                jedis.setex(cacheKey, ttlSeconds > 0 ? ttlSeconds : defaultTtlSeconds, value);
                logger.debug("Cached result for key: {}", key);
            } else {
                localCache.put(cacheKey, result);
            }
        } catch (Exception e) {
            logger.warn("Failed to cache result in Redis: {}. Using local cache.", e.getMessage());
            localCache.put(cacheKey, result);
        }
    }

    public void put(String key, UnifiedQueryResult result) {
        put(key, result, defaultTtlSeconds);
    }

    public UnifiedQueryResult get(String key) {
        if (key == null) {
            return null;
        }

        String cacheKey = CACHE_PREFIX + key;

        try (Jedis jedis = getJedis()) {
            if (jedis != null) {
                String value = jedis.get(cacheKey);
                if (value != null) {
                    UnifiedQueryResult result = JsonUtils.fromJson(value, UnifiedQueryResult.class);
                    if (result != null) {
                        result.setFromCache(true);
                        logger.debug("Cache hit for key: {}", key);
                    }
                    return result;
                }
            }
        } catch (Exception e) {
            logger.warn("Failed to get cache from Redis: {}", e.getMessage());
        }

        UnifiedQueryResult localResult = localCache.get(cacheKey);
        if (localResult != null) {
            localResult.setFromCache(true);
            logger.debug("Local cache hit for key: {}", key);
        }
        return localResult;
    }

    public void invalidate(String key) {
        if (key == null) {
            return;
        }

        String cacheKey = CACHE_PREFIX + key;

        try (Jedis jedis = getJedis()) {
            if (jedis != null) {
                jedis.del(cacheKey);
                logger.debug("Invalidated cache for key: {}", key);
            }
        } catch (Exception e) {
            logger.warn("Failed to invalidate cache: {}", e.getMessage());
        }

        localCache.remove(cacheKey);
    }

    public void invalidateMetric(String metricName) {
        if (metricName == null) {
            return;
        }

        String metricKey = METRIC_KEYS_PREFIX + metricName;

        try (Jedis jedis = getJedis()) {
            if (jedis != null) {
                Set<String> keys = jedis.smembers(metricKey);
                if (keys != null && !keys.isEmpty()) {
                    for (String key : keys) {
                        jedis.del(key);
                    }
                    jedis.del(metricKey);
                    logger.debug("Invalidated {} cache entries for metric: {}", keys.size(), metricName);
                }
            }
        } catch (Exception e) {
            logger.warn("Failed to invalidate metric cache: {}", e.getMessage());
        }
    }

    public void invalidateAll() {
        try (Jedis jedis = getJedis()) {
            if (jedis != null) {
                Set<String> keys = jedis.keys(CACHE_PREFIX + "*");
                if (keys != null && !keys.isEmpty()) {
                    jedis.del(keys.toArray(new String[0]));
                    logger.debug("Invalidated {} cache entries", keys.size());
                }
            }
        } catch (Exception e) {
            logger.warn("Failed to invalidate all cache: {}", e.getMessage());
        }

        localCache.clear();
    }

    public boolean exists(String key) {
        if (key == null) {
            return false;
        }

        String cacheKey = CACHE_PREFIX + key;

        try (Jedis jedis = getJedis()) {
            if (jedis != null) {
                return jedis.exists(cacheKey);
            }
        } catch (Exception e) {
            logger.warn("Failed to check cache existence: {}", e.getMessage());
        }

        return localCache.containsKey(cacheKey);
    }

    public long getCacheSize() {
        try (Jedis jedis = getJedis()) {
            if (jedis != null) {
                Set<String> keys = jedis.keys(CACHE_PREFIX + "*");
                return keys != null ? keys.size() : 0;
            }
        } catch (Exception e) {
            logger.warn("Failed to get cache size: {}", e.getMessage());
        }

        return localCache.size();
    }

    public Map<String, Object> getCacheStats() {
        Map<String, Object> stats = new java.util.HashMap<>();
        stats.put("enabled", enabled);
        stats.put("localCacheSize", localCache.size());
        stats.put("defaultTtlSeconds", defaultTtlSeconds);

        try (Jedis jedis = getJedis()) {
            if (jedis != null) {
                Set<String> keys = jedis.keys(CACHE_PREFIX + "*");
                stats.put("redisCacheSize", keys != null ? keys.size() : 0);
            }
        } catch (Exception e) {
            stats.put("redisCacheSize", -1);
            stats.put("redisError", e.getMessage());
        }

        return stats;
    }

    private Jedis getJedis() {
        if (!enabled || jedisPool == null) {
            return null;
        }
        try {
            return jedisPool.getResource();
        } catch (Exception e) {
            logger.warn("Failed to get Redis connection: {}", e.getMessage());
            return null;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getDefaultTtlSeconds() {
        return defaultTtlSeconds;
    }

    public void setDefaultTtlSeconds(int defaultTtlSeconds) {
        this.defaultTtlSeconds = defaultTtlSeconds;
    }

    public void close() {
        if (jedisPool != null && !jedisPool.isClosed()) {
            jedisPool.close();
        }
        localCache.clear();
        logger.info("Redis cache manager closed");
    }
}
