package com.enterprise.job.repository;

import com.enterprise.job.entity.Job;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class JobRepositoryTest {

    @Autowired
    private JobRepository jobRepository;

    @Test
    void repositoryQueriesByDepartmentStatusAndSearch() {
        Job job = new Job(
                "Distributed Systems Engineer", "Platform", "Java 21, Kafka, MySQL",
                "Senior", "Remote", "FULL_TIME", "$170k", "Build distributed systems", "5+ yrs", "OPEN", 1L
        );
        jobRepository.saveAndFlush(job);

        assertThat(jobRepository.findByDepartmentIgnoreCase("platform")).hasSize(1);
        assertThat(jobRepository.findByStatusIgnoreCase("open")).hasSize(1);
        assertThat(jobRepository.findByTitleContainingIgnoreCaseOrDepartmentContainingIgnoreCaseOrRequiredSkillsContainingIgnoreCase(
                "Kafka", "Kafka", "Kafka")).hasSize(1);
    }
}
