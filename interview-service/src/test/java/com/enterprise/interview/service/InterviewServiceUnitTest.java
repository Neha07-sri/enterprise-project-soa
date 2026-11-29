package com.enterprise.interview.service;

import com.enterprise.interview.dto.RescheduleInterviewRequest;
import com.enterprise.interview.entity.Interview;
import com.enterprise.interview.repository.InterviewRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InterviewServiceUnitTest {

    @Mock
    private InterviewRepository interviewRepository;

    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private InterviewService interviewService;

    @Test
    void scheduleInterviewNotifiesBothInterviewerAndCandidate() {
        Interview interview = new Interview(
                12L, 5L, "Arjun Rao", 2L, "Cloud Architect",
                4L, "Dr. Sarah Jenkins", LocalDateTime.now().plusDays(2),
                60, "TECHNICAL", "https://meet.company.com/room-1", "SCHEDULED"
        );
        interview.setCandidateEmail("arjun.rao@techmail.com");

        when(interviewRepository.save(any(Interview.class))).thenAnswer(inv -> {
            Interview saved = inv.getArgument(0);
            saved.setId(55L);
            return saved;
        });
        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("ok", true)));

        Interview result = interviewService.scheduleInterview(interview);

        assertThat(result.getId()).isEqualTo(55L);
        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(restTemplate, times(3)).postForEntity(urlCaptor.capture(), any(), eq(Map.class));
        assertThat(urlCaptor.getAllValues()).containsExactlyInAnyOrder(
                "http://NOTIFICATION-SERVICE/api/notifications",
                "http://NOTIFICATION-SERVICE/api/notifications/status",
                "http://APPLICATION-SERVICE/api/applications/12/sync-status"
        );
    }

    @Test
    void rescheduleCancelAndFeedbackNotifyCandidateStatusEndpoint() {
        Interview existing = new Interview(
                15L, 8L, "Priya Sharma", 3L, "Java Engineer",
                4L, "Dr. Sarah Jenkins", LocalDateTime.now().plusDays(2),
                45, "TECHNICAL", "https://meet.company.com/room-2", "SCHEDULED"
        );
        existing.setId(88L);
        existing.setCandidateEmail("priya.sharma@cloudnet.io");

        when(interviewRepository.findById(88L)).thenReturn(Optional.of(existing));
        when(interviewRepository.save(any(Interview.class))).thenAnswer(inv -> inv.getArgument(0));
        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("ok", true)));

        RescheduleInterviewRequest reschedule = new RescheduleInterviewRequest();
        reschedule.setScheduledTime(LocalDateTime.now().plusDays(3));
        reschedule.setReason("Panel shift");

        Interview rescheduled = interviewService.rescheduleInterview(88L, reschedule);
        assertThat(rescheduled.getStatus()).isEqualTo("RESCHEDULED");
        assertThat(rescheduled.getRescheduledCount()).isEqualTo(1);

        Interview evaluated = interviewService.submitFeedback(88L, Map.of("rating", 5, "feedback", "Strong Hire"));
        assertThat(evaluated.getStatus()).isEqualTo("COMPLETED");

        Interview cancelled = interviewService.cancelInterview(88L, "Position filled");
        assertThat(cancelled.getStatus()).isEqualTo("CANCELLED");

        verify(restTemplate, atLeast(3)).postForEntity(
                eq("http://NOTIFICATION-SERVICE/api/notifications/status"),
                any(),
                eq(Map.class)
        );
    }
}
