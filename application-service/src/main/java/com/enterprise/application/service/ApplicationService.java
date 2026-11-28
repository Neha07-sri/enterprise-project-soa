package com.enterprise.application.service;

import com.enterprise.application.entity.Application;
import com.enterprise.application.exception.BadRequestException;
import com.enterprise.application.exception.DuplicateApplicationException;
import com.enterprise.application.exception.ResourceNotFoundException;
import com.enterprise.application.repository.ApplicationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class ApplicationService {

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private InterServiceClient interServiceClient;

    @Transactional
    public Application createApplication(Application application) {
        if (application == null) {
            throw new BadRequestException("Application payload cannot be null");
        }
        if (application.getCandidateId() == null) {
            throw new BadRequestException("Candidate ID is required");
        }
        if (application.getCandidateId() <= 0) {
            throw new BadRequestException("Invalid candidate ID provided: " + application.getCandidateId());
        }
        if (application.getJobId() == null) {
            throw new BadRequestException("Job ID is required");
        }
        if (application.getJobId() <= 0) {
            throw new BadRequestException("Invalid job ID provided: " + application.getJobId());
        }

        if (applicationRepository.existsByCandidateIdAndJobId(application.getCandidateId(), application.getJobId())) {
            throw new DuplicateApplicationException("Candidate has already applied for this job");
        }

        Map<String, Object> candidateInfo = interServiceClient.verifyCandidateExists(application.getCandidateId());
        Map<String, Object> jobInfo = interServiceClient.verifyJobExists(application.getJobId());

        if ((application.getCandidateName() == null || application.getCandidateName().isBlank())
                && candidateInfo != null && candidateInfo.get("fullName") != null) {
            application.setCandidateName(candidateInfo.get("fullName").toString());
        }
        if ((application.getCandidateEmail() == null || application.getCandidateEmail().isBlank())
                && candidateInfo != null && candidateInfo.get("email") != null) {
            application.setCandidateEmail(candidateInfo.get("email").toString());
        }
        if ((application.getJobTitle() == null || application.getJobTitle().isBlank())
                && jobInfo != null && jobInfo.get("title") != null) {
            application.setJobTitle(jobInfo.get("title").toString());
        }
        if ((application.getDepartment() == null || application.getDepartment().isBlank())
                && jobInfo != null && jobInfo.get("department") != null) {
            application.setDepartment(jobInfo.get("department").toString());
        }

        Application saved = applicationRepository.save(application);
        interServiceClient.notifyApplicationCreated(
                saved.getRecruiterId(),
                "recruiter@company.com",
                saved.getCandidateName(),
                saved.getJobTitle()
        );
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Application> getAllApplications() {
        return applicationRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Application> getAllApplications(String status) {
        if (status != null && !status.isBlank()) {
            return applicationRepository.findByStatusIgnoreCase(status);
        }
        return applicationRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Application getApplicationById(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid application ID provided");
        }
        return applicationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found with ID: " + id));
    }

    @Transactional(readOnly = true)
    public List<Application> getApplicationsByCandidateId(Long candidateId) {
        if (candidateId == null || candidateId <= 0) {
            throw new BadRequestException("Invalid candidate ID provided");
        }
        return applicationRepository.findByCandidateId(candidateId);
    }

    @Transactional(readOnly = true)
    public List<Application> getApplicationsByJobId(Long jobId) {
        if (jobId == null || jobId <= 0) {
            throw new BadRequestException("Invalid job ID provided");
        }
        return applicationRepository.findByJobId(jobId);
    }

    @Transactional
    public Application updateApplication(Long id, Application updated) {
        Application existing = getApplicationById(id);
        if (updated.getCandidateName() != null) existing.setCandidateName(updated.getCandidateName());
        if (updated.getCandidateEmail() != null) existing.setCandidateEmail(updated.getCandidateEmail());
        if (updated.getJobTitle() != null) existing.setJobTitle(updated.getJobTitle());
        if (updated.getDepartment() != null) existing.setDepartment(updated.getDepartment());
        if (updated.getStatus() != null && !updated.getStatus().isBlank()) existing.setStatus(updated.getStatus());
        if (updated.getRecruiterId() != null) existing.setRecruiterId(updated.getRecruiterId());
        if (updated.getRecruiterName() != null) existing.setRecruiterName(updated.getRecruiterName());
        if (updated.getCoverLetter() != null) existing.setCoverLetter(updated.getCoverLetter());
        if (updated.getMatchScore() != null) existing.setMatchScore(updated.getMatchScore());
        return applicationRepository.save(existing);
    }

    @Transactional
    public Application updateStatus(Long id, String status) {
        if (status == null || status.isBlank()) {
            throw new BadRequestException("Application status is required");
        }
        Application app = getApplicationById(id);
        app.setStatus(status);
        return applicationRepository.save(app);
    }

    @Transactional
    public Application assignRecruiter(Long id, Long recruiterId, String recruiterName) {
        if (recruiterId == null || recruiterId <= 0) {
            throw new BadRequestException("Valid recruiter ID is required");
        }
        Application app = getApplicationById(id);
        app.setRecruiterId(recruiterId);
        app.setRecruiterName(recruiterName);
        return applicationRepository.save(app);
    }

    @Transactional
    public void deleteApplication(Long id) {
        Application app = getApplicationById(id);
        applicationRepository.delete(app);
    }
}
