package com.enterprise.notification.service;

import com.enterprise.notification.dto.EmailOtpRequest;
import com.enterprise.notification.dto.StatusNotificationRequest;
import com.enterprise.notification.dto.StatusNotificationResponse;
import com.enterprise.notification.entity.Notification;
import com.enterprise.notification.exception.EmailDeliveryException;
import com.enterprise.notification.repository.NotificationRepository;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dispatches transactional password-reset OTP emails via Spring Boot Mail
 * without logging or persisting plain-text OTP codes.
 */
@Service
public class EmailNotificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationService.class);

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired
    private NotificationRepository notificationRepository;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${app.mail.from:}")
    private String mailFrom;

    @Transactional
    public void sendPasswordResetOtpEmail(EmailOtpRequest request) {
        if (mailSender == null || isBlankOrPlaceholder(mailUsername) || isBlankOrPlaceholder(mailPassword)) {
            throw new EmailDeliveryException(
                    "SMTP email delivery is not configured. Configure MAIL_USERNAME and MAIL_PASSWORD (Gmail App Password) in .env.");
        }

        String senderAddress = !isBlankOrPlaceholder(mailFrom) ? mailFrom : mailUsername;
        String displayName = (request.getRecipientName() != null && !request.getRecipientName().isBlank())
                ? request.getRecipientName()
                : "TalentFlow User";

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(senderAddress);
            helper.setTo(request.getEmail());
            helper.setSubject("TalentFlow Password Reset Verification Code");

            String htmlBody = "<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:520px;margin:0 auto;padding:24px;background:#0f172a;color:#e2e8f0;border-radius:12px;\">"
                    + "<h2 style=\"color:#22d3ee;margin-top:0;\">TalentFlow Password Reset</h2>"
                    + "<p>Hello " + escapeHtml(displayName) + ",</p>"
                    + "<p>We received a request to reset your TalentFlow account password. Use the verification code below:</p>"
                    + "<div style=\"font-size:28px;font-weight:700;letter-spacing:6px;text-align:center;padding:16px;margin:20px 0;background:#1e293b;color:#38bdf8;border-radius:8px;border:1px solid #334155;\">"
                    + escapeHtml(request.getOtp())
                    + "</div>"
                    + "<p style=\"font-size:13px;color:#94a3b8;\">This code expires in <strong>" + request.getExpiryMinutes() + " minutes</strong> and can only be used once. "
                    + "If you did not request a password reset, you can safely ignore this email.</p>"
                    + "</div>";

            helper.setText(htmlBody, true);
            mailSender.send(message);

            // Persist a sanitized audit notification (never store the OTP)
            Notification auditNotification = new Notification(
                    null,
                    request.getEmail(),
                    "Password Reset OTP Sent",
                    "A password reset verification code was dispatched to your registered email.",
                    "PASSWORD_RESET_OTP"
            );
            notificationRepository.save(auditNotification);
            log.info("Password reset OTP email dispatched to {}", request.getEmail());
        } catch (EmailDeliveryException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to dispatch password reset email to {}: {}", request.getEmail(), ex.getMessage());
            throw new EmailDeliveryException("Failed to deliver OTP email. Please verify SMTP configuration and try again.", ex);
        }
    }

    /**
     * Persists an in-app candidate status notification and attempts transactional email delivery
     * when SMTP credentials are configured. Email delivery failure does not roll back in-app persistence.
     */
    @Transactional
    public StatusNotificationResponse sendStatusNotification(StatusNotificationRequest request) {
        String eventType = (request.getEventType() != null && !request.getEventType().isBlank())
                ? request.getEventType().trim()
                : "CANDIDATE_STATUS_UPDATE";

        Notification notification = new Notification(
                request.getRecipientId(),
                request.getRecipientEmail().trim().toLowerCase(),
                request.getTitle(),
                request.getMessage(),
                eventType
        );
        Notification saved = notificationRepository.save(notification);

        if (mailSender == null || isBlankOrPlaceholder(mailUsername) || isBlankOrPlaceholder(mailPassword)) {
            return new StatusNotificationResponse(saved, false);
        }

        String senderAddress = !isBlankOrPlaceholder(mailFrom) ? mailFrom : mailUsername;
        String displayName = (request.getRecipientName() != null && !request.getRecipientName().isBlank())
                ? request.getRecipientName()
                : "Candidate";

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(senderAddress);
            helper.setTo(request.getRecipientEmail());
            helper.setSubject("TalentFlow Update: " + request.getTitle());

            StringBuilder details = new StringBuilder();
            if (request.getJobTitle() != null && !request.getJobTitle().isBlank()) {
                details.append("<p><strong>Role:</strong> ").append(escapeHtml(request.getJobTitle())).append("</p>");
            }
            if (request.getStatusBadge() != null && !request.getStatusBadge().isBlank()) {
                details.append("<p><strong>Status:</strong> ").append(escapeHtml(request.getStatusBadge())).append("</p>");
            }
            if (request.getScheduledTime() != null && !request.getScheduledTime().isBlank()) {
                details.append("<p><strong>Scheduled Time:</strong> ").append(escapeHtml(request.getScheduledTime())).append("</p>");
            }
            if (request.getMeetingLink() != null && !request.getMeetingLink().isBlank()) {
                details.append("<p><strong>Meeting Link:</strong> ").append(escapeHtml(request.getMeetingLink())).append("</p>");
            }

            String htmlBody = "<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:560px;margin:0 auto;padding:24px;background:#0f172a;color:#e2e8f0;border-radius:12px;\">"
                    + "<h2 style=\"color:#22d3ee;margin-top:0;\">" + escapeHtml(request.getTitle()) + "</h2>"
                    + "<p>Hello " + escapeHtml(displayName) + ",</p>"
                    + "<p>" + escapeHtml(request.getMessage()) + "</p>"
                    + details
                    + "<p style=\"font-size:12px;color:#94a3b8;margin-top:20px;\">Log in to the TalentFlow Candidate Portal to view your latest status and interview schedule.</p>"
                    + "</div>";

            helper.setText(htmlBody, true);
            mailSender.send(message);
            return new StatusNotificationResponse(saved, true);
        } catch (Exception ex) {
            log.warn("Status notification saved in-app (id={}), but SMTP email failed: {}", saved.getId(), ex.getMessage());
            return new StatusNotificationResponse(saved, false);
        }
    }

    private boolean isBlankOrPlaceholder(String value) {
        return value == null || value.isBlank()
                || value.contains("your_gmail")
                || value.contains("your_app_password");
    }

    private String escapeHtml(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
