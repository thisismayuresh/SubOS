package com.subos.lottery.common.locking;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class DistributedLockService {

    private static final Logger log = LoggerFactory.getLogger(DistributedLockService.class);

    private static final String ACQUIRE_DATABASE_LOCK_SQL = "select pg_try_advisory_xact_lock(?)";
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            """
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """,
            Long.class
    );

    private final StringRedisTemplate redisTemplate;
    private final DataSource dataSource;

    public DistributedLockService(StringRedisTemplate redisTemplate, DataSource dataSource) {
        this.redisTemplate = redisTemplate;
        this.dataSource = dataSource;
    }

    public boolean runWithLock(String lockName, Duration ttl, Runnable work) {
        Optional<RedisLockHandle> handle;
        try {
            handle = tryAcquireRedisLock(lockName, ttl);
        } catch (DataAccessException redisException) {
            log.warn(
                    "Redis unavailable while acquiring lock '{}'; using PostgreSQL advisory lock fallback ({}).",
                    lockName,
                    redisException.getMessage()
            );
            return runWithDatabaseLock(lockName, work);
        }

        if (handle.isEmpty()) {
            log.debug("Skipping work for {} because another instance holds the lock.", lockName);
            return false;
        }

        try {
            work.run();
            return true;
        } finally {
            releaseRedisLock(handle.get());
        }
    }

    private Optional<RedisLockHandle> tryAcquireRedisLock(String lockName, Duration ttl) {
        String token = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockName, token, ttl);
        if (!Boolean.TRUE.equals(acquired)) {
            return Optional.empty();
        }
        return Optional.of(new RedisLockHandle(lockName, token));
    }

    private void releaseRedisLock(RedisLockHandle handle) {
        try {
            Long deleted = redisTemplate.execute(
                    RELEASE_SCRIPT,
                    java.util.List.of(handle.lockName()),
                    handle.token()
            );
            if (deleted == null || deleted == 0L) {
                log.debug("Lock {} was already released or expired.", handle.lockName());
            }
        } catch (DataAccessException redisException) {
            log.warn(
                    "Redis unavailable while releasing lock '{}'; the lock will expire after its TTL ({}).",
                    handle.lockName(),
                    redisException.getMessage()
            );
        }
    }

    private boolean runWithDatabaseLock(String lockName, Runnable work) {
        long advisoryLockKey = advisoryLockKey(lockName);
        try (Connection connection = dataSource.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                if (!tryAcquireDatabaseLock(connection, advisoryLockKey)) {
                    connection.rollback();
                    log.debug("Skipping work for {} because another instance holds the database lock.", lockName);
                    return false;
                }

                work.run();
                connection.commit();
                return true;
            } catch (RuntimeException | SQLException exception) {
                rollbackQuietly(connection, lockName, exception);
                throw exception;
            } finally {
                restoreAutoCommit(connection, originalAutoCommit, lockName);
            }
        } catch (SQLException exception) {
            log.error(
                    "Unable to use PostgreSQL advisory lock fallback for '{}'; skipping work.",
                    lockName,
                    exception
            );
            return false;
        }
    }

    private boolean tryAcquireDatabaseLock(Connection connection, long advisoryLockKey) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(ACQUIRE_DATABASE_LOCK_SQL)) {
            statement.setLong(1, advisoryLockKey);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() && resultSet.getBoolean(1);
            }
        }
    }

    private void rollbackQuietly(Connection connection, String lockName, Exception originalException) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            log.warn(
                    "Unable to roll back lock transaction for '{}'; the connection close will release the lock.",
                    lockName,
                    rollbackException
            );
            originalException.addSuppressed(rollbackException);
        }
    }

    private void restoreAutoCommit(Connection connection, boolean originalAutoCommit, String lockName) {
        try {
            connection.setAutoCommit(originalAutoCommit);
        } catch (SQLException exception) {
            log.debug("Unable to restore auto-commit for lock '{}'.", lockName, exception);
        }
    }

    private long advisoryLockKey(String lockName) {
        return UUID.nameUUIDFromBytes(lockName.getBytes(StandardCharsets.UTF_8)).getMostSignificantBits();
    }

    private record RedisLockHandle(String lockName, String token) {
    }
}
