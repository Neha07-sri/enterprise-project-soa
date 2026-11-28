package com.enterprise.candidate.repository;

import com.enterprise.candidate.entity.Candidate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class CandidateRepositoryTest {

    @Autowired
    private CandidateRepository candidateRepository;

    @Test
    void repositorySavesQueriesByEmailAndSkills() {
        Candidate c = new Candidate("Test Candidate", "test.repo@example.com", "555-1234",
                "Austin", "Java Developer", "Java, Spring Boot, MySQL", 5,
                "B.S. CS", "https://example.com/resume.pdf", "Summary", "ACTIVE");
        Candidate saved = candidateRepository.save(c);

        assertThat(saved.getId()).isNotNull();
        assertThat(candidateRepository.findByEmail("test.repo@example.com")).isPresent();

        List<Candidate> bySkills = candidateRepository.findBySkillsContainingIgnoreCase("MySQL");
        assertThat(bySkills).hasSize(1);
    }
}
