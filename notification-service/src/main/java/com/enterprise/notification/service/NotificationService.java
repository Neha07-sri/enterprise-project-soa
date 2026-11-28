package com.enterprise.notification.service;

import com.enterprise.notification.entity.Notification;
import com.enterprise.notification.exception.BadRequestException;
import com.enterprise.notification.exception.ResourceNotFoundException;
import com.enterprise.notification.repository.NotificationRepository;
import org.springframework.beans.factory.annotation.Autowired;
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
    public List<Notification> getNotificationsForUser(Long userId, String email) {
        if (userId != null) {
            return notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId);
        } else if (email != null && !email.isBlank()) {
            return notificationRepository.findByRecipientEmailOrderByCreatedAtDesc(email);
        }
        return getAllNotifications();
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
    public Notification markAsRead(Long id) {
        Notification notification = getNotificationById(id);
        notification.setRead(true);
        return notificationRepository.save(notification);
    }

    @Transactional
    public void deleteNotification(Long id) {
        Notification notification = getNotificationById(id);
        notificationRepository.delete(notification);
    }
}
