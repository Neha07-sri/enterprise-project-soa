package com.enterprise.interview.service;

import com.enterprise.interview.entity.Interview;
import com.enterprise.interview.exception.SchedulingConflictException;
import com.enterprise.interview.repository.InterviewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class InterviewServiceConcurrencyTest {

    @Autowired
    private InterviewService interviewService;

    @Autowired
    private InterviewRepository interviewRepository;

    @BeforeEach
    void cleanUp() {
        interviewRepository.deleteAll();
    }

    @Test
    void simultaneousBookingsForSameInterviewerAllowOnlyOneAndRejectConflicts() throws Exception {
        int threads = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);

        LocalDateTime slot = LocalDateTime.now().plusDays(5).withHour(11).withMinute(0).withSecond(0).withNano(0);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger conflictCount = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final long applicationId = 800L + i;
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                try {
                    startLatch.await(5, TimeUnit.SECONDS);
                    Interview interview = new Interview(
                            applicationId,
                            10L + applicationId,
                            "Concurrent Candidate " + applicationId,
                            20L,
                            "Backend Engineer",
                            777L,
                            "Panel Lead",
                            slot,
                            60,
                            "TECHNICAL",
                            "https://meet.company.com/concurrent-" + applicationId,
                            "SCHEDULED"
                    );
                    interview.setCandidateEmail("cand" + applicationId + "@test.com");
                    interviewService.scheduleInterview(interview);
                    successCount.incrementAndGet();
                } catch (SchedulingConflictException ex) {
                    conflictCount.incrementAndGet();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }));
        }

        assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
        startLatch.countDown();

        for (Future<?> f : futures) {
            f.get(15, TimeUnit.SECONDS);
        }
        executor.shutdown();

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(conflictCount.get()).isEqualTo(threads - 1);
        assertThat(interviewRepository.findByInterviewerId(777L)).hasSize(1);
    }
}
