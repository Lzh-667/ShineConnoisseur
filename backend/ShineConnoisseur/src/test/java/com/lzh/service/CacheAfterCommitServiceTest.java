package com.lzh.service;

import com.lzh.service.impl.CacheAfterCommitServiceImpl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class CacheAfterCommitServiceTest {
    @AfterEach
    void clearTransactionState() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    @Test
    void evictsOnlyAfterCommit() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        TaskScheduler scheduler = mock(TaskScheduler.class);
        var service = new CacheAfterCommitServiceImpl(redis, scheduler);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();

        service.evict("测试", "cache:a", "cache:b", "cache:a");
        verifyNoInteractions(redis);

        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit());
        verify(redis).delete(List.of("cache:a", "cache:b"));
    }

    @Test
    void schedulesRetryWhenRedisIsTemporarilyUnavailable() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        TaskScheduler scheduler = mock(TaskScheduler.class);
        var service = new CacheAfterCommitServiceImpl(redis, scheduler);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        doThrow(new IllegalStateException("redis down")).when(redis).delete(List.of("cache:a"));

        service.evict("测试", "cache:a");
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit());

        verify(scheduler).schedule(any(Runnable.class), any(Instant.class));
    }

    @Test
    void rejectsRegistrationOutsideTransaction() {
        var service = new CacheAfterCommitServiceImpl(mock(StringRedisTemplate.class), mock(TaskScheduler.class));
        assertThrows(IllegalStateException.class, () -> service.evict("测试", "cache:a"));
    }

    @Test
    void rollbackDoesNotInvalidateCache() {
        var redis = mock(StringRedisTemplate.class);
        var scheduler = mock(TaskScheduler.class);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        new CacheAfterCommitServiceImpl(redis, scheduler).evict("回滚测试", "cache:a");
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(
                org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK));
        verifyNoInteractions(redis, scheduler);
    }

    @Test
    void persistentRedisFailureStopsAfterThreeAttemptsWithoutFailingCommittedBusiness() {
        var redis = mock(StringRedisTemplate.class);
        var scheduler = mock(TaskScheduler.class);
        var pending = new java.util.ArrayList<Runnable>();
        doAnswer(call -> { pending.add(call.getArgument(0)); return null; })
                .when(scheduler).schedule(any(Runnable.class), any(Instant.class));
        doThrow(new IllegalStateException("Redis 持续不可用")).when(redis).delete(List.of("cache:a"));
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        new CacheAfterCommitServiceImpl(redis, scheduler).evict("有限重试", "cache:a");
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit());
        pending.get(0).run();
        pending.get(1).run();
        org.junit.jupiter.api.Assertions.assertEquals(2, pending.size());
        verify(redis, times(3)).delete(List.of("cache:a"));
        verify(scheduler, times(2)).schedule(any(Runnable.class), any(Instant.class));
    }
}
