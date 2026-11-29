package com.enterprise.interview.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

public class RescheduleInterviewRequest {

    @NotNull(message = "New scheduled time is required")
    private LocalDateTime scheduledTime;

    private Integer durationMinutes;
    private String meetingLink;
    private Long interviewerId;
    private String interviewerName;
    private String reason;

    public RescheduleInterviewRequest() {}

    public LocalDateTime getScheduledTime() { return scheduledTime; }
    public void setScheduledTime(LocalDateTime scheduledTime) { this.scheduledTime = scheduledTime; }

    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }

    public String getMeetingLink() { return meetingLink; }
    public void setMeetingLink(String meetingLink) { this.meetingLink = meetingLink; }

    public Long getInterviewerId() { return interviewerId; }
    public void setInterviewerId(Long interviewerId) { this.interviewerId = interviewerId; }

    public String getInterviewerName() { return interviewerName; }
    public void setInterviewerName(String interviewerName) { this.interviewerName = interviewerName; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
