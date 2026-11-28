package com.enterprise.application.repository;

import com.enterprise.application.entity.Application;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class ApplicationRepositoryTest {

    @Autowired
    private ApplicationRepository applicationRepository;

    @Test
    void repositoryQueriesAndUniqueConstraintPreventDuplicates() {
        Application a1 = new Application(
                101L, "Alice", "alice@example.com",
                201L, "Java Lead", "Engineering", "APPLIED",
                3L, "Lead Recruiter", "Cover note", 92
        );
        applicationRepository.saveAndFlush(a1);

        assertThat(applicationRepository.existsByCandidateIdAndJobId(101L, 201L)).isTrue();
        assertThat(applicationRepository.findByCandidateId(101L)).hasSize(1);
        assertThat(applicationRepository.findByJobId(201L)).hasSize(1);
        assertThat(applicationRepository.findByStatusIgnoreCase("applied")).hasSize(1);

        Application duplicate = new Application(
                101L, "Alice", "alice@example.com",
                201L, "Java Lead", "Engineering", "APPLIED",
                3L, "Lead Recruiter", "Duplicate", 90
        );
        assertThatThrownBy(() -> applicationRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
