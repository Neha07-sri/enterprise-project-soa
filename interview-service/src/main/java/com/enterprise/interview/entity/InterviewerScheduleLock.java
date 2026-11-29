package com.enterprise.interview.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Per-interviewer row lock table used to serialize concurrent interview booking
 * and rescheduling transactions at the database level via SELECT ... FOR UPDATE.
 */
@Entity
@Table(name = "interviewer_schedule_locks")
public class InterviewerScheduleLock {

    @Id
    private Long interviewerId;

    public InterviewerScheduleLock() {}

    public InterviewerScheduleLock(Long interviewerId) {
        this.interviewerId = interviewerId;
    }

    public Long getInterviewerId() { return interviewerId; }
    public void setInterviewerId(Long interviewerId) { this.interviewerId = interviewerId; }
}
