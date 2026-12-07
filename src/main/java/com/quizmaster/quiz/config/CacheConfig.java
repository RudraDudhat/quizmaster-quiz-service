package com.quizmaster.quiz.config;

import com.quizmaster.quiz.dto.internal.QuizSnapshotResponse;
import com.quizmaster.quiz.dto.response.CategoryResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.RedisSerializer;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;

/**
 * Redis cache for hot, read-mostly data (cache-aside).
 *
 * How it works:
 *  - READ  : a method annotated with @Cacheable looks in Redis first; on a miss
 *            it runs, and its result is stored in Redis with a TTL.
 *  - WRITE : services never put the new value into Redis. They save to
 *            PostgreSQL and delete the Redis key (see QuizCacheEvictor); the
 *            next read reloads the fresh data.
 *
 * Redis is optional at runtime: if it is unreachable, the error handler below
 * logs a warning and the request falls through to PostgreSQL.
 */
@Configuration
@EnableCaching
@Slf4j
public class CacheConfig implements CachingConfigurer {

    /** Full quiz definition served to attempt-service. Key = quiz UUID. */
    public static final String QUIZ_SNAPSHOT = "quizSnapshot";

    /** The category list shown on admin forms. Single entry. */
    public static final String CATEGORIES = "categories";

    /** Every key this service writes starts with this, e.g. quiz-service:quizSnapshot::&lt;uuid&gt;. */
    static final String KEY_PREFIX = "quiz-service:";

    @Bean
    public RedisCacheManager cacheManager(
            RedisConnectionFactory connectionFactory,
            @Value("${app.cache.quiz-snapshot-ttl:10m}") Duration snapshotTtl,
            @Value("${app.cache.categories-ttl:1h}") Duration categoriesTtl) {

        RedisCacheConfiguration base = RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith(KEY_PREFIX)
                .disableCachingNullValues();

        // SCAN (not KEYS) when a whole cache is cleared, so Redis is never blocked.
        RedisCacheWriter writer = RedisCacheWriter.nonLockingRedisCacheWriter(
                connectionFactory, BatchStrategies.scan(500));

        return RedisCacheManager.builder(writer)
                .cacheDefaults(base.entryTtl(Duration.ofMinutes(5)))
                .withCacheConfiguration(QUIZ_SNAPSHOT, base
                        .entryTtl(snapshotTtl)
                        .serializeValuesWith(SerializationPair.fromSerializer(quizSnapshotSerializer())))
                .withCacheConfiguration(CATEGORIES, base
                        .entryTtl(categoriesTtl)
                        .serializeValuesWith(SerializationPair.fromSerializer(categoryListSerializer())))
                // Only the caches declared above exist; a typo in a cache name fails fast.
                .disableCreateOnMissingCache()
                .build();
    }

    // One typed JSON serializer per cache: values are stored as plain JSON with
    // no Java class names inside them.

    static RedisSerializer<QuizSnapshotResponse> quizSnapshotSerializer() {
        return new JacksonJsonRedisSerializer<>(QuizSnapshotResponse.class);
    }

    static RedisSerializer<List<CategoryResponse>> categoryListSerializer() {
        return new JacksonJsonRedisSerializer<>(JsonMapper.shared().getTypeFactory()
                .constructCollectionType(List.class, CategoryResponse.class));
    }

    /**
     * A cache must never break a request. If Redis is down or a stored value
     * cannot be read, log it and carry on as a cache miss.
     */
    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache read failed ({} / {}): {}", cache.getName(), key, e.getMessage());
            }

            @Override
            public void handleCachePutError(RuntimeException e, Cache cache, Object key, Object value) {
                log.warn("Cache write failed ({} / {}): {}", cache.getName(), key, e.getMessage());
            }

            @Override
            public void handleCacheEvictError(RuntimeException e, Cache cache, Object key) {
                log.warn("Cache evict failed ({} / {}): {}", cache.getName(), key, e.getMessage());
            }

            @Override
            public void handleCacheClearError(RuntimeException e, Cache cache) {
                log.warn("Cache clear failed ({}): {}", cache.getName(), e.getMessage());
            }
        };
    }
}
