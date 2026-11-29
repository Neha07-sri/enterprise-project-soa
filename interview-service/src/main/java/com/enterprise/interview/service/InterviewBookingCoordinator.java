package com.enterprise.interview.service;

import com.enterprise.interview.dto.RescheduleInterviewRequest;
import com.enterprise.interview.entity.Interview;
import com.enterprise.interview.exception.BadRequestException;
import com.enterprise.interview.exception.ResourceNotFoundException;
import com.enterprise.interview.exception.SchedulingConflictException;
import com.enterprise.interview.repository.InterviewRepository;
import com.enterprise.interview.repository.InterviewerScheduleLockRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Handles database-locked interview persistence and interviewer double-booking checks
 * inside explicit transactions, kept separate from HTTP notification calls so DB row locks
 * are never held across network I/O.
 */
@Service
public class InterviewBookingCoordinator {

    private static final int DEFAULT_DURATION_MINUTES = 45;

    @Autowired
    private InterviewRepository interviewRepository;

    @Autowired
    private InterviewerScheduleLockRepository lockRepository;

    @Autowired
    private LockRowInitializer lockRowInitializer;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Interview scheduleWithConflictLock(Interview interview) {
        if (interview.getInterviewerId() != null && interview.getScheduledTime() != null) {
            acquireLockAndCheckConflict(
                    interview.getInterviewerId(),
                    interview.getScheduledTime(),
                    interview.getDurationMinutes(),
                    null
            );
        }
        return interviewRepository.save(interview);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Interview updateWithConflictLock(Long id, Interview updated) {
        Interview existing = interviewRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Interview record not found with ID: " + id));

        Long targetInterviewerId = updated.getInterviewerId() != null ? updated.getInterviewerId() : existing.getInterviewerId();
        LocalDateTime targetTime = updated.getScheduledTime() != null ? updated.getScheduledTime() : existing.getScheduledTime();
        Integer targetDuration = updated.getDurationMinutes() != null ? updated.getDurationMinutes() : existing.getDurationMinutes();
        String targetStatus = updated.getStatus() != null ? updated.getStatus() : existing.getStatus();

        boolean activeSlot = targetStatus == null
                || (!"CANCELLED".equalsIgnoreCase(targetStatus) && !"COMPLETED".equalsIgnoreCase(targetStatus));

        if (activeSlot && targetInterviewerId != null && targetTime != null) {
            acquireLockAndCheckConflict(targetInterviewerId, targetTime, targetDuration, existing.getId());
        }

        existing.setInterviewerId(updated.getInterviewerId());
        existing.setInterviewerName(updated.getInterviewerName());
        if (updated.getInterviewerEmail() != null && !updated.getInterviewerEmail().isBlank()) {
            existing.setInterviewerEmail(updated.getInterviewerEmail());
        }
        existing.setScheduledTime(updated.getScheduledTime());
        existing.setDurationMinutes(updated.getDurationMinutes());
        existing.setInterviewType(updated.getInterviewType());
        existing.setMeetingLink(updated.getMeetingLink());
        if (updated.getCandidateEmail() != null && !updated.getCandidateEmail().isBlank()) {
            existing.setCandidateEmail(updated.getCandidateEmail());
        }
        if (updated.getNotes() != null) {
            existing.setNotes(updated.getNotes());
        }
        if (updated.getStatus() != null) {
            existing.setStatus(updated.getStatus());
        }
        return interviewRepository.save(existing);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Interview rescheduleWithConflictLock(Long id, RescheduleInterviewRequest request) {
        Interview existing = interviewRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Interview record not found with ID: " + id));

        if ("CANCELLED".equalsIgnoreCase(existing.getStatus()) || "COMPLETED".equalsIgnoreCase(existing.getStatus())) {
            throw new BadRequestException("Cannot reschedule an interview with status: " + existing.getStatus());
        }

        Long targetInterviewerId = request.getInterviewerId() != null
                ? request.getInterviewerId()
                : existing.getInterviewerId();
        Integer targetDuration = request.getDurationMinutes() != null
                ? request.getDurationMinutes()
                : existing.getDurationMinutes();

        if (targetInterviewerId != null) {
            acquireLockAndCheckConflict(targetInterviewerId, request.getScheduledTime(), targetDuration, existing.getId());
        }

        existing.setScheduledTime(request.getScheduledTime());
        if (targetDuration != null && targetDuration > 0) {
            existing.setDurationMinutes(targetDuration);
        }
        if (request.getMeetingLink() != null && !request.getMeetingLink().isBlank()) {
            existing.setMeetingLink(request.getMeetingLink());
        }
        if (request.getInterviewerId() != null) {
            existing.setInterviewerId(request.getInterviewerId());
        }
        if (request.getInterviewerName() != null && !request.getInterviewerName().isBlank()) {
            existing.setInterviewerName(request.getInterviewerName());
        }
        if (request.getReason() != null && !request.getReason().isBlank()) {
            existing.setNotes("Rescheduled: " + request.getReason().trim());
        }
        existing.setStatus("RESCHEDULED");
        int count = existing.getRescheduledCount() != null ? existing.getRescheduledCount() : 0;
        existing.setRescheduledCount(count + 1);

        return interviewRepository.save(existing);
    }

    private void acquireLockAndCheckConflict(Long interviewerId,
                                             LocalDateTime candidateStart,
                                             Integer durationMinutes,
                                             Long excludeInterviewId) {
        lockRowInitializer.ensureRowCommitted(interviewerId);
        lockRepository.findByInterviewerIdForUpdate(interviewerId)
                .orElseThrow(() -> new IllegalStateException("Failed to acquire schedule lock for interviewer " + interviewerId));

        int effectiveDuration = (durationMinutes != null && durationMinutes > 0) ? durationMinutes : DEFAULT_DURATION_MINUTES;
        LocalDateTime candidateEnd = candidateStart.plusMinutes(effectiveDuration);

        List<Interview> activeInterviews = interviewRepository.findActiveInterviewsForInterviewerForUpdate(interviewerId);
        for (Interview active : activeInterviews) {
            if (excludeInterviewId != null && excludeInterviewId.equals(active.getId())) {
                continue;
            }
            if (active.getScheduledTime() == null) {
                continue;
            }
            int activeDuration = (active.getDurationMinutes() != null && active.getDurationMinutes() > 0)
                    ? active.getDurationMinutes()
                    : DEFAULT_DURATION_MINUTES;
            LocalDateTime activeStart = active.getScheduledTime();
            LocalDateTime activeEnd = activeStart.plusMinutes(activeDuration);

            // Half-open overlap check: [startA, endA) intersects [startB, endB)
            if (activeStart.isBefore(candidateEnd) && candidateStart.isBefore(activeEnd)) {
                throw new SchedulingConflictException(String.format(
                        "Interviewer %s is already booked between %s and %s.",
                        active.getInterviewerName() != null ? active.getInterviewerName() : ("#" + interviewerId),
                        activeStart,
                        activeEnd));
            }
        }
    }

    @Service
    static class LockRowInitializer {
        @Autowired
        private InterviewerScheduleLockRepository lockRepository;

        @Transactional(propagation = Propagation.REQUIRES_NEW)
        public void ensureRowCommitted(Long interviewerId) {
            lockRepository.ensureLockRowExists(interviewerId);
        }
    }
}
