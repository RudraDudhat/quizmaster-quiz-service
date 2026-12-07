package com.quizmaster.quiz.cache;

import com.quizmaster.quiz.config.CacheConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.UUID;

/**
 * Deletes cached entries when the data behind them changes.
 *
 * Call these from the service method that performs the write. The delete runs
 * AFTER the database transaction commits: deleting earlier would let a
 * concurrent read reload the old row and put it straight back into Redis.
 *
 * A failed delete never fails the request (the write is already committed);
 * the entry then simply expires by its TTL.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class QuizCacheEvictor {

    private final CacheManager cacheManager;

    /** One quiz changed (settings, status, or its list of questions). */
    public void quizSnapshot(UUID quizUuid) {
        afterCommit(() -> {
            Cache cache = cacheManager.getCache(CacheConfig.QUIZ_SNAPSHOT);
            if (cache != null) cache.evict(quizUuid);
        });
    }

    /**
     * A question-bank question changed. It can belong to several quizzes, so
     * every cached snapshot is dropped.
     */
    public void allQuizSnapshots() {
        afterCommit(() -> clear(CacheConfig.QUIZ_SNAPSHOT));
    }

    /** A category changed, or a quiz changed (the list carries a quiz count per category). */
    public void categories() {
        afterCommit(() -> clear(CacheConfig.CATEGORIES));
    }

    private void clear(String cacheName) {
        Cache cache = cacheManager.getCache(cacheName);
        if (cache != null) cache.clear();
    }

    private void afterCommit(Runnable eviction) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    runSafely(eviction);
                }
            });
        } else {
            runSafely(eviction);
        }
    }

    private void runSafely(Runnable eviction) {
        try {
            eviction.run();
        } catch (RuntimeException e) {
            log.warn("Cache eviction failed; the entry will expire by TTL: {}", e.getMessage());
        }
    }
}
