package com.enterprise.notification.service;

import com.enterprise.notification.entity.Notification;
import com.enterprise.notification.exception.BadRequestException;
import com.enterprise.notification.exception.ResourceNotFoundException;
import com.enterprise.notification.repository.NotificationRepository;
import com.enterprise.notification.security.NotificationAuthPrincipal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    @Autowired
    private NotificationRepository notificationRepository;

    @Transactional
    public Notification sendNotification(Notification notification) {
        if (notification == null) {
            throw new BadRequestException("Notification payload cannot be null");
        }
        return notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public List<Notification> getAllNotifications() {
        return notificationRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<Notification> getNotificationsForCaller(Long userId, String email, NotificationAuthPrincipal principal) {
        if (principal == null) {
            throw new AccessDeniedException("Authentication principal is required");
        }
        if (principal.isCandidate()) {
            if (email != null && !email.isBlank() && !email.trim().equalsIgnoreCase(principal.email())) {
                throw new AccessDeniedException("Access denied: candidates cannot query notifications by another email");
            }
            if (userId != null && (principal.userId() == null || !userId.equals(principal.userId()))) {
                throw new AccessDeniedException("Access denied: candidates cannot query notifications by another userId");
            }
            return notificationRepository.findByRecipientEmailIgnoreCaseOrderByCreatedAtDesc(principal.email());
        }
        return getNotificationsForUser(userId, email);
    }

    @Transactional(readOnly = true)
    public List<Notification> getNotificationsForUser(Long userId, String email) {
        if (userId != null) {
            return notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId);
        } else if (email != null && !email.isBlank()) {
            return notificationRepository.findByRecipientEmailIgnoreCaseOrderByCreatedAtDesc(email.trim());
        }
        return getAllNotifications();
    }

    @Transactional(readOnly = true)
    public Notification getNotificationByIdForCaller(Long id, NotificationAuthPrincipal principal) {
        if (principal == null) {
            throw new AccessDeniedException("Authentication principal is required");
        }
        Notification notification = getNotificationById(id);
        enforceCandidateOwnership(notification, principal);
        return notification;
    }

    @Transactional(readOnly = true)
    public Notification getNotificationById(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid notification ID provided: " + id);
        }
        return notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with ID: " + id));
    }

    @Transactional
    public Notification updateNotification(Long id, Notification updated) {
        Notification existing = getNotificationById(id);
        existing.setRecipientId(updated.getRecipientId());
        existing.setRecipientEmail(updated.getRecipientEmail());
        existing.setTitle(updated.getTitle());
        existing.setMessage(updated.getMessage());
        if (updated.getType() != null) {
            existing.setType(updated.getType());
        }
        existing.setRead(updated.isRead());
        return notificationRepository.save(existing);
    }

    @Transactional
    public Notification markAsReadForCaller(Long id, NotificationAuthPrincipal principal) {
        Notification notification = getNotificationByIdForCaller(id, principal);
        notification.setRead(true);
        return notificationRepository.save(notification);
    }

    @Transactional
    public Notification markAsRead(Long id) {
        Notification notification = getNotificationById(id);
        notification.setRead(true);
        return notificationRepository.save(notification);
    }

    private void enforceCandidateOwnership(Notification notification, NotificationAuthPrincipal principal) {
        if (principal.isCandidate()) {
            String ownerEmail = notification.getRecipientEmail();
            if (ownerEmail == null || !ownerEmail.trim().equalsIgnoreCase(principal.email())) {
                throw new AccessDeniedException("Access denied: you may only access your own notifications");
            }
        }
    }

    @Transactional
    public void deleteNotification(Long id) {
        Notification notification = getNotificationById(id);
        notificationRepository.delete(notification);
    }
}
