package com.enterprise.job.service;

import com.enterprise.job.entity.Job;
import com.enterprise.job.exception.BadRequestException;
import com.enterprise.job.exception.ResourceNotFoundException;
import com.enterprise.job.repository.JobRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobServiceUnitTest {

    @Mock
    private JobRepository jobRepository;

    @InjectMocks
    private JobService jobService;

    @Test
    void createJobValidatesTitleAndDepartment() {
        Job missingTitle = new Job("", "Engineering", null, null, null, null, null, null, null, null, null);
        assertThatThrownBy(() -> jobService.createJob(missingTitle))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("title");

        Job missingDept = new Job("Backend Engineer", " ", null, null, null, null, null, null, null, null, null);
        assertThatThrownBy(() -> jobService.createJob(missingDept))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Department");
    }

    @Test
    void updateStatusUpdatesExistingJobAndRejectsBlankStatus() {
        Job existing = new Job("Backend Engineer", "Engineering", "Java", "Senior",
                "Remote", "FULL_TIME", "$150k", "Desc", "Req", "OPEN", 1L);
        existing.setId(5L);

        when(jobRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> inv.getArgument(0));

        Job updated = jobService.updateJobStatus(5L, "CLOSED");
        assertThat(updated.getStatus()).isEqualTo("CLOSED");

        assertThatThrownBy(() -> jobService.updateJobStatus(5L, " "))
                .isInstanceOf(BadRequestException.class);

        when(jobRepository.findById(404L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> jobService.getJobById(404L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
