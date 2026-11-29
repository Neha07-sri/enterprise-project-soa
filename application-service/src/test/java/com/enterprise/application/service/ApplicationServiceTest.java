package com.enterprise.application.service;

import com.enterprise.application.entity.Application;
import com.enterprise.application.exception.DuplicateApplicationException;
import com.enterprise.application.exception.ResourceNotFoundException;
import com.enterprise.application.exception.ServiceUnavailableException;
import com.enterprise.application.repository.ApplicationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    private ApplicationRepository applicationRepository;

    @Mock
    private InterServiceClient interServiceClient;

    @InjectMocks
    private ApplicationService applicationService;

    @Test
    void createApplicationValidatesViaInterServiceAndEnrichesFields() {
        Application app = new Application();
        app.setCandidateId(10L);
        app.setJobId(20L);

        when(applicationRepository.existsByCandidateIdAndJobId(10L, 20L)).thenReturn(false);
        when(interServiceClient.verifyCandidateExists(10L))
                .thenReturn(Map.of("fullName", "Jane Doe", "email", "jane@example.com"));
        when(interServiceClient.verifyJobExists(20L))
                .thenReturn(Map.of("title", "Java Architect", "department", "Engineering"));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> {
            Application saved = inv.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        Application result = applicationService.createApplication(app);

        assertThat(result.getId()).isEqualTo(99L);
        assertThat(result.getCandidateName()).isEqualTo("Jane Doe");
        assertThat(result.getJobTitle()).isEqualTo("Java Architect");
        verify(interServiceClient).notifyApplicationCreated(any(), any(), eq("Jane Doe"), eq("Java Architect"));
    }

    @Test
    void createApplicationThrows409OnDuplicate() {
        Application app = new Application();
        app.setCandidateId(10L);
        app.setJobId(20L);

        when(applicationRepository.existsByCandidateIdAndJobId(10L, 20L)).thenReturn(true);

        assertThatThrownBy(() -> applicationService.createApplication(app))
                .isInstanceOf(DuplicateApplicationException.class);
        verifyNoInteractions(interServiceClient);
    }

    @Test
    void createApplicationPropagates404FromDownstreamService() {
        Application app = new Application();
        app.setCandidateId(999L);
        app.setJobId(20L);

        when(applicationRepository.existsByCandidateIdAndJobId(999L, 20L)).thenReturn(false);
        when(interServiceClient.verifyCandidateExists(999L))
                .thenThrow(new ResourceNotFoundException("Candidate not found with ID: 999"));

        assertThatThrownBy(() -> applicationService.createApplication(app))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createApplicationPropagates503FromDownstreamService() {
        Application app = new Application();
        app.setCandidateId(998L);
        app.setJobId(20L);

        when(applicationRepository.existsByCandidateIdAndJobId(998L, 20L)).thenReturn(false);
        when(interServiceClient.verifyCandidateExists(998L))
                .thenThrow(new ServiceUnavailableException("Candidate Service is currently unavailable."));

        assertThatThrownBy(() -> applicationService.createApplication(app))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    void updateStatusPersistsNewStatusAndTriggersCandidateNotification() {
        Application existing = new Application(
                10L, "Jane Doe", "jane@example.com",
                20L, "Java Architect", "Engineering", "APPLIED",
                3L, "Lead Recruiter", "Cover letter", 90
        );
        existing.setId(77L);

        when(applicationRepository.findById(77L)).thenReturn(Optional.of(existing));
        when(applicationRepository.save(any(Application.class))).thenAnswer(inv -> inv.getArgument(0));

        Application updated = applicationService.updateStatus(77L, "SHORTLISTED");

        assertThat(updated.getStatus()).isEqualTo("SHORTLISTED");
        verify(interServiceClient).notifyCandidateStatusChange(
                10L, "jane@example.com", "Jane Doe", "Java Architect", "SHORTLISTED");
    }
}
