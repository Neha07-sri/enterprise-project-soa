package com.enterprise.notification.controller;

import com.enterprise.notification.dto.EmailOtpRequest;
import com.enterprise.notification.dto.StatusNotificationRequest;
import com.enterprise.notification.dto.StatusNotificationResponse;
import com.enterprise.notification.entity.Notification;
import com.enterprise.notification.security.NotificationAuthPrincipal;
import com.enterprise.notification.service.EmailNotificationService;
import com.enterprise.notification.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private EmailNotificationService emailNotificationService;

    @PostMapping("/email/otp")
    public ResponseEntity<Map<String, String>> sendOtpEmail(@Valid @RequestBody EmailOtpRequest request) {
        emailNotificationService.sendPasswordResetOtpEmail(request);
        return ResponseEntity.ok(Map.of("message", "OTP email dispatched successfully"));
    }

    @PostMapping("/status")
    public ResponseEntity<StatusNotificationResponse> sendCandidateStatusNotification(
            @Valid @RequestBody StatusNotificationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(emailNotificationService.sendStatusNotification(request));
    }

    @PostMapping
    public ResponseEntity<Notification> createNotification(@Valid @RequestBody Notification notification) {
        return ResponseEntity.status(HttpStatus.CREATED).body(notificationService.sendNotification(notification));
    }

    @GetMapping
    public ResponseEntity<List<Notification>> getAllNotifications(
            @RequestParam(name = "userId", required = false) Long userId,
            @RequestParam(name = "email", required = false) String email,
            Authentication authentication) {
        return ResponseEntity.ok(notificationService.getNotificationsForCaller(userId, email, resolvePrincipal(authentication)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Notification> getNotificationById(
            @PathVariable("id") Long id,
            Authentication authentication) {
        return ResponseEntity.ok(notificationService.getNotificationByIdForCaller(id, resolvePrincipal(authentication)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Notification> updateNotification(@PathVariable("id") Long id, @Valid @RequestBody Notification notification) {
        return ResponseEntity.ok(notificationService.updateNotification(id, notification));
    }

    @PutMapping("/{id}/read")
    public ResponseEntity<Notification> markAsRead(
            @PathVariable("id") Long id,
            Authentication authentication) {
        return ResponseEntity.ok(notificationService.markAsReadForCaller(id, resolvePrincipal(authentication)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteNotification(@PathVariable("id") Long id) {
        notificationService.deleteNotification(id);
        return ResponseEntity.noContent().build();
    }

    private NotificationAuthPrincipal resolvePrincipal(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof NotificationAuthPrincipal principal) {
            return principal;
        }
        return null;
    }
}
