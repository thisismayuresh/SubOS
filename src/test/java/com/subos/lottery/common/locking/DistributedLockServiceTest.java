package com.subos.lottery.common.locking;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class DistributedLockServiceTest {

    @Test
    void fallsBackToPostgresAdvisoryLockWhenRedisIsUnavailable() throws Exception {
        StringRedisTemplate unavailableRedis = new StringRedisTemplate() {
            @Override
            public ValueOperations<String, String> opsForValue() {
                throw new RedisConnectionFailureException("Redis is down");
            }
        };
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet resultSet = mock(ResultSet.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getBoolean(1)).thenReturn(true);

        DistributedLockService lockService = new DistributedLockService(unavailableRedis, dataSource);
        AtomicBoolean workRan = new AtomicBoolean(false);

        boolean acquired = lockService.runWithLock(
                "jobs:test-lock",
                Duration.ofSeconds(10),
                () -> workRan.set(true)
        );

        assertTrue(acquired);
        assertTrue(workRan.get());
        verify(connection).setAutoCommit(false);
        verify(statement).setLong(anyInt(), anyLong());
        verify(connection).commit();
        verify(connection).setAutoCommit(true);
    }
}
