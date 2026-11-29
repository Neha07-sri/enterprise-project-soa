package com.enterprise.application.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;

@Entity
@Table(name = "job_applications", uniqueConstraints = {
        @UniqueConstraint(name = "uq_candidate_job", columnNames = {"candidateId", "jobId"})
})
public class Application {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "Candidate ID is required")
    @Positive(message = "Invalid candidate ID provided")
    @Column(nullable = false)
    private Long candidateId;

    private String candidateName;
    private String candidateEmail;

    @NotNull(message = "Job ID is required")
    @Positive(message = "Invalid job ID provided")
    @Column(nullable = false)
    private Long jobId;

    private String jobTitle;
    private String department;

    private LocalDateTime appliedDate;
    private String status; // APPLIED, IN_REVIEW, SHORTLISTED, REJECTED, HIRED

    private Long recruiterId;
    private String recruiterName;

    @Column(length = 2000)
    private String coverLetter;

    @Min(value = 0, message = "Match score must be at least 0")
    @Max(value = 100, message = "Match score must not exceed 100")
    private Integer matchScore;

    @Column(length = 1000)
    private String rejectionReason;

    @Column(length = 2000)
    private String notes;

    private LocalDateTime createdAt;

    public Application() {}

    public Application(Long candidateId, String candidateName, String candidateEmail,
                       Long jobId, String jobTitle, String department, String status,
                       Long recruiterId, String recruiterName, String coverLetter, Integer matchScore) {
        this.candidateId = candidateId;
        this.candidateName = candidateName;
        this.candidateEmail = candidateEmail;
        this.jobId = jobId;
        this.jobTitle = jobTitle;
        this.department = department;
        this.appliedDate = LocalDateTime.now();
        this.status = status != null ? status : "APPLIED";
        this.recruiterId = recruiterId;
        this.recruiterName = recruiterName;
        this.coverLetter = coverLetter;
        this.matchScore = matchScore != null ? matchScore : 85;
        this.createdAt = LocalDateTime.now();
    }

    @PrePersist
    public void prePersist() {
        if (this.appliedDate == null) this.appliedDate = LocalDateTime.now();
        if (this.createdAt == null) this.createdAt = LocalDateTime.now();
        if (this.status == null) this.status = "APPLIED";
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCandidateId() { return candidateId; }
    public void setCandidateId(Long candidateId) { this.candidateId = candidateId; }

    public String getCandidateName() { return candidateName; }
    public void setCandidateName(String candidateName) { this.candidateName = candidateName; }

    public String getCandidateEmail() { return candidateEmail; }
    public void setCandidateEmail(String candidateEmail) { this.candidateEmail = candidateEmail; }

    public Long getJobId() { return jobId; }
    public void setJobId(Long jobId) { this.jobId = jobId; }

    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }

    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }

    public LocalDateTime getAppliedDate() { return appliedDate; }
    public void setAppliedDate(LocalDateTime appliedDate) { this.appliedDate = appliedDate; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Long getRecruiterId() { return recruiterId; }
    public void setRecruiterId(Long recruiterId) { this.recruiterId = recruiterId; }

    public String getRecruiterName() { return recruiterName; }
    public void setRecruiterName(String recruiterName) { this.recruiterName = recruiterName; }

    public String getCoverLetter() { return coverLetter; }
    public void setCoverLetter(String coverLetter) { this.coverLetter = coverLetter; }

    public Integer getMatchScore() { return matchScore; }
    public void setMatchScore(Integer matchScore) { this.matchScore = matchScore; }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
