package com.enterprise.candidate.service;

import com.enterprise.candidate.entity.Candidate;
import com.enterprise.candidate.exception.BadRequestException;
import com.enterprise.candidate.exception.ResourceNotFoundException;
import com.enterprise.candidate.repository.CandidateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CandidateServiceUnitTest {

    @Mock
    private CandidateRepository candidateRepository;

    @InjectMocks
    private CandidateService candidateService;

    @Test
    void createCandidateReturnsExistingProfileWhenEmailAlreadyExists() {
        Candidate existing = new Candidate();
        existing.setId(7L);
        existing.setEmail("alex@example.com");
        when(candidateRepository.findByEmail("alex@example.com")).thenReturn(Optional.of(existing));

        Candidate input = new Candidate();
        input.setEmail("alex@example.com");
        Candidate result = candidateService.createCandidate(input);

        assertThat(result.getId()).isEqualTo(7L);
        verify(candidateRepository, never()).save(any());
    }

    @Test
    void getAllCandidatesPrioritizesStatusThenSkillsThenQueryFilters() {
        when(candidateRepository.findBySkillsContainingIgnoreCase("Spring"))
                .thenReturn(List.of(new Candidate()));

        List<Candidate> results = candidateService.getAllCandidates(null, "Spring", null);

        assertThat(results).hasSize(1);
        verify(candidateRepository).findBySkillsContainingIgnoreCase("Spring");
    }

    @Test
    void invalidIdAndMissingRecordThrowExpectedExceptions() {
        assertThatThrownBy(() -> candidateService.getCandidateById(0L))
                .isInstanceOf(BadRequestException.class);

        when(candidateRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> candidateService.getCandidateById(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
