package com.example.DevTutor.repository;

import com.example.DevTutor.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "limitDbUrl", matches = ".+")
class UserRepositoryLimitTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getProperty("limitDbUrl"));
        registry.add("spring.datasource.username", () -> "root");
        registry.add("spring.datasource.password", () -> "test");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired
    private UserRepository userRepository;

    private Long userId;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        User user = new User();
        user.setName("Limit Test");
        user.setEmail("limit@test.com");
        user.setPassword("x");
        userId = userRepository.save(user).getId();
    }

    @Test
    void freeLimitAllows20AndRejects21st() {
        assertEquals(20, sendMessages(21, 20));
    }

    @Test
    void proLimitAllows30AndRejects31st() {
        assertEquals(30, sendMessages(31, 30));
    }

    @Test
    void counterResetsOnNewDay() {
        sendMessages(20, 20);
        assertEquals(0, userRepository.useOneMessage(userId, TODAY, 20));

        assertEquals(1, userRepository.useOneMessage(userId, TODAY.plusDays(1), 20));
        assertEquals(1, userRepository.findById(userId).orElseThrow().getMessagesToday());
    }

    @Test
    void concurrentRequestsAtLimitAllowOnlyOne() throws Exception {
        sendMessages(19, 20);
        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return userRepository.useOneMessage(userId, TODAY, 20);
            }));
        }
        start.countDown();

        int allowed = 0;
        for (Future<Integer> result : results) {
            allowed += result.get();
        }
        pool.shutdown();

        assertEquals(1, allowed);
        assertEquals(20, userRepository.findById(userId).orElseThrow().getMessagesToday());
    }

    private int sendMessages(int count, int limit) {
        int allowed = 0;
        for (int i = 0; i < count; i++) {
            allowed += userRepository.useOneMessage(userId, TODAY, limit);
        }
        return allowed;
    }

    @Test
    void onePdfPerDayThenAllowedNextDay() {
        assertEquals(1, userRepository.usePdfUpload(userId, TODAY));
        assertEquals(0, userRepository.usePdfUpload(userId, TODAY));
        assertEquals(1, userRepository.usePdfUpload(userId, TODAY.plusDays(1)));
    }

    @Test
    void concurrentPdfUploadsAllowOnlyOne() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return userRepository.usePdfUpload(userId, TODAY);
            }));
        }
        start.countDown();

        int allowed = 0;
        for (Future<Integer> result : results) {
            allowed += result.get();
        }
        pool.shutdown();

        assertEquals(1, allowed);
    }
}
