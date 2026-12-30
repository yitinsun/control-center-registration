package com.yitinsun.registration.persistence;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.yitinsun.registration.api.RegisterRequest;
import com.yitinsun.registration.application.AuthResult;
import com.yitinsun.registration.application.AuthService;
import com.yitinsun.registration.domain.RefreshToken;
import com.yitinsun.registration.security.RefreshTokenHasher;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class RefreshTokenRepositoryTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private RefreshTokenRepository refreshTokens;

    @Autowired
    private RefreshTokenHasher hasher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void findByTokenHashForUpdateReturnsRowAndSerializesConcurrentRefresh() throws Exception {
        String email = "repo-" + UUID.randomUUID() + "@example.com";
        String username = "repo" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        AuthResult registered = authService.register(
                new RegisterRequest("Ada Lovelace", username, email, "twelve-chars!"),
                "127.0.0.1",
                "test");
        String hash = hasher.hash(registered.rawRefreshToken());
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        RefreshToken locked = tx.execute(status -> refreshTokens.findByTokenHashForUpdate(hash).orElseThrow());
        assertFalse(locked.isRevoked());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();
        Future<?> first = pool.submit(() -> rotate(start, registered.rawRefreshToken(), successes, failures));
        Future<?> second = pool.submit(() -> rotate(start, registered.rawRefreshToken(), successes, failures));
        start.countDown();
        first.get(20, TimeUnit.SECONDS);
        second.get(20, TimeUnit.SECONDS);
        pool.shutdownNow();

        RefreshToken after = refreshTokens.findByTokenHash(hash).orElseThrow();
        assertTrue(after.isRevoked());
        assertTrue(successes.get() >= 1);
        assertTrue(failures.get() >= 1 || successes.get() == 1);
    }

    private void rotate(
            CountDownLatch start,
            String rawToken,
            AtomicInteger successes,
            AtomicInteger failures) {
        try {
            start.await(5, TimeUnit.SECONDS);
            authService.rotateRefreshToken(rawToken, "127.0.0.1", "test");
            successes.incrementAndGet();
        } catch (Exception ex) {
            failures.incrementAndGet();
        }
    }
}
