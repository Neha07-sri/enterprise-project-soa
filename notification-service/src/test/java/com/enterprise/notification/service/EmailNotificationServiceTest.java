package com.enterprise.notification.service;

import com.enterprise.notification.dto.EmailOtpRequest;
import com.enterprise.notification.dto.StatusNotificationRequest;
import com.enterprise.notification.dto.StatusNotificationResponse;
import com.enterprise.notification.entity.Notification;
import com.enterprise.notification.exception.EmailDeliveryException;
import com.enterprise.notification.repository.NotificationRepository;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailNotificationServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private NotificationRepository notificationRepository;

    @InjectMocks
    private EmailNotificationService emailNotificationService;

    @Test
    void missingSmtpCredentialsFailFastWithoutSendingOrSaving() {
        ReflectionTestUtils.setField(emailNotificationService, "mailUsername", "");
        ReflectionTestUtils.setField(emailNotificationService, "mailPassword", "");

        EmailOtpRequest request = new EmailOtpRequest("user@company.com", "User", "123456", 5);

        assertThatThrownBy(() -> emailNotificationService.sendPasswordResetOtpEmail(request))
                .isInstanceOf(EmailDeliveryException.class)
                .hasMessageContaining("SMTP email delivery is not configured");

        verifyNoInteractions(mailSender, notificationRepository);
    }

    @Test
    void sendsEmailAndSavesSanitizedAuditNotificationWithoutOtp() {
        ReflectionTestUtils.setField(emailNotificationService, "mailUsername", "sender@gmail.com");
        ReflectionTestUtils.setField(emailNotificationService, "mailPassword", "app-password-16ch");
        ReflectionTestUtils.setField(emailNotificationService, "mailFrom", "sender@gmail.com");

        MimeMessage mimeMessage = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);

        EmailOtpRequest request = new EmailOtpRequest("user@company.com", "User", "654321", 5);
        emailNotificationService.sendPasswordResetOtpEmail(request);

        verify(mailSender).send(any(MimeMessage.class));

        ArgumentCaptor<Notification> notifCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(notifCaptor.capture());
        Notification saved = notifCaptor.getValue();
        assertThat(saved.getRecipientEmail()).isEqualTo("user@company.com");
        assertThat(saved.getType()).isEqualTo("PASSWORD_RESET_OTP");
        assertThat(saved.getMessage()).doesNotContain("654321");
    }

    @Test
    void statusNotificationPersistsInAppEvenWhenSmtpUnconfigured() {
        ReflectionTestUtils.setField(emailNotificationService, "mailUsername", "");
        ReflectionTestUtils.setField(emailNotificationService, "mailPassword", "");
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(42L);
            return n;
        });

        StatusNotificationRequest req = new StatusNotificationRequest();
        req.setRecipientId(5L);
        req.setRecipientEmail("Candidate@Example.com");
        req.setRecipientName("Jane Candidate");
        req.setTitle("Interview Scheduled");
        req.setMessage("Your technical interview has been scheduled.");
        req.setEventType("INTERVIEW_SCHEDULED");

        StatusNotificationResponse response = emailNotificationService.sendStatusNotification(req);

        assertThat(response.isEmailSent()).isFalse();
        assertThat(response.getNotification().getId()).isEqualTo(42L);
        assertThat(response.getNotification().getRecipientEmail()).isEqualTo("candidate@example.com");
        verifyNoInteractions(mailSender);
    }

    @Test
    void statusNotificationSendsHtmlEmailWhenSmtpConfigured() {
        ReflectionTestUtils.setField(emailNotificationService, "mailUsername", "sender@gmail.com");
        ReflectionTestUtils.setField(emailNotificationService, "mailPassword", "app-password-16ch");
        ReflectionTestUtils.setField(emailNotificationService, "mailFrom", "sender@gmail.com");

        MimeMessage mimeMessage = new MimeMessage((Session) null);
        when(mailSender.createMimeMessage()).thenReturn(mimeMessage);
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        StatusNotificationRequest req = new StatusNotificationRequest();
        req.setRecipientEmail("candidate@example.com");
        req.setRecipientName("Jane");
        req.setTitle("Application Shortlisted");
        req.setMessage("Congratulations, you were shortlisted.");
        req.setEventType("APPLICATION_STATUS_UPDATED");
        req.setJobTitle("Backend Engineer");

        StatusNotificationResponse response = emailNotificationService.sendStatusNotification(req);

        assertThat(response.isEmailSent()).isTrue();
        verify(mailSender).send(any(MimeMessage.class));
        verify(notificationRepository).save(any(Notification.class));
    }
}
