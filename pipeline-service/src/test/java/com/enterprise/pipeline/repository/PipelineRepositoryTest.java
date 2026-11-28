package com.enterprise.pipeline.repository;

import com.enterprise.pipeline.entity.CandidatePipeline;
import com.enterprise.pipeline.entity.PipelineHistory;
import com.enterprise.pipeline.entity.PipelineStage;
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
class PipelineRepositoryTest {

    @Autowired
    private CandidatePipelineRepository candidatePipelineRepository;

    @Autowired
    private PipelineHistoryRepository pipelineHistoryRepository;

    @Test
    void repositoryPersistsPipelineAndHistoryRelationshipAndDeletesCleanly() {
        CandidatePipeline pipeline = candidatePipelineRepository.save(new CandidatePipeline(
                888L, 10L, "Repo Tester", "repo.tester@example.com",
                "Java, MySQL", 5, 20L, "Backend Dev", PipelineStage.APPLIED, 3L, "Lead Recruiter"
        ));

        pipelineHistoryRepository.save(new PipelineHistory(
                pipeline.getId(), null, PipelineStage.APPLIED, 3L, "Lead Recruiter", "Initialized"
        ));
        pipelineHistoryRepository.save(new PipelineHistory(
                pipeline.getId(), PipelineStage.APPLIED, PipelineStage.SCREENING, 3L, "Lead Recruiter", "Screened"
        ));

        assertThat(candidatePipelineRepository.findByApplicationId(888L)).isPresent();
        assertThat(candidatePipelineRepository.findByJobId(20L)).hasSize(1);

        List<PipelineHistory> history = pipelineHistoryRepository.findByPipelineIdOrderByTimestampDesc(pipeline.getId());
        assertThat(history).hasSize(2);

        pipelineHistoryRepository.deleteByPipelineId(pipeline.getId());
        candidatePipelineRepository.delete(pipeline);
        assertThat(candidatePipelineRepository.findById(pipeline.getId())).isEmpty();
    }
}
