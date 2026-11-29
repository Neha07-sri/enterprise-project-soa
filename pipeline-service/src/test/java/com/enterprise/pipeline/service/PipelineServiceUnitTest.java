package com.enterprise.pipeline.service;

import com.enterprise.pipeline.dto.MoveStageRequest;
import com.enterprise.pipeline.entity.CandidatePipeline;
import com.enterprise.pipeline.entity.PipelineHistory;
import com.enterprise.pipeline.entity.PipelineStage;
import com.enterprise.pipeline.repository.CandidatePipelineRepository;
import com.enterprise.pipeline.repository.PipelineHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PipelineServiceUnitTest {

    @Mock
    private CandidatePipelineRepository candidatePipelineRepository;

    @Mock
    private PipelineHistoryRepository pipelineHistoryRepository;

    @Spy
    private StageTransitionValidator stageTransitionValidator = new StageTransitionValidator();

    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private PipelineService pipelineService;

    private CandidatePipeline sample;

    @BeforeEach
    void setUp() {
        sample = new CandidatePipeline(
                90L, 12L, "Priya Sharma", "priya@cloudnet.io",
                "Java, Kubernetes", 6, 4L, "Cloud Architect",
                PipelineStage.APPLIED, 3L, "Lead Recruiter"
        );
        sample.setId(25L);
    }

    @Test
    void moveStageRecordsHistoryAndNotifiesBothRecruiterAndCandidate() {
        when(candidatePipelineRepository.findById(25L)).thenReturn(Optional.of(sample));
        when(candidatePipelineRepository.save(any(CandidatePipeline.class))).thenAnswer(inv -> inv.getArgument(0));
        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenReturn(ResponseEntity.ok(Map.of("ok", true)));

        MoveStageRequest request = new MoveStageRequest(PipelineStage.SCREENING, 3L, "Recruiter", "Strong profile");
        CandidatePipeline moved = pipelineService.moveStage(25L, request);

        assertThat(moved.getCurrentStage()).isEqualTo(PipelineStage.SCREENING);
        verify(pipelineHistoryRepository).save(any(PipelineHistory.class));

        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(restTemplate, times(3)).postForEntity(urlCaptor.capture(), any(), eq(Map.class));
        assertThat(urlCaptor.getAllValues()).containsExactlyInAnyOrder(
                "http://NOTIFICATION-SERVICE/api/notifications",
                "http://NOTIFICATION-SERVICE/api/notifications/status",
                "http://APPLICATION-SERVICE/api/applications/90/sync-status"
        );
    }

    @Test
    void moveStageRejectsDisallowedJumpUnlessForceMoveIsTrue() {
        when(candidatePipelineRepository.findById(25L)).thenReturn(Optional.of(sample));

        MoveStageRequest illegal = new MoveStageRequest(PipelineStage.HIRED, 3L, "Recruiter", "Skip");
        assertThatThrownBy(() -> pipelineService.moveStage(25L, illegal))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid stage transition");

        verify(candidatePipelineRepository, never()).save(any());
    }

    @Test
    void analyticsComputesStageDistributionAndConversionRate() {
        CandidatePipeline hired = new CandidatePipeline(
                91L, 13L, "Hired Dev", "h@test.com", "Java", 5, 4L, "Dev",
                PipelineStage.HIRED, 3L, "Recruiter"
        );
        when(candidatePipelineRepository.findAll()).thenReturn(List.of(sample, hired));

        Map<String, Object> analytics = pipelineService.getAnalytics();

        assertThat(analytics.get("totalCandidates")).isEqualTo(2L);
        assertThat(analytics.get("hired")).isEqualTo(1L);
        assertThat(analytics.get("activeInPipeline")).isEqualTo(1L);
        assertThat(analytics.get("conversionRatePercentage")).isEqualTo(50.0);
    }
}
