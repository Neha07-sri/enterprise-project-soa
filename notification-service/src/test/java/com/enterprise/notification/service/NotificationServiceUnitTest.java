package com.enterprise.notification.service;

import com.enterprise.notification.entity.Notification;
import com.enterprise.notification.repository.NotificationRepository;
import com.enterprise.notification.security.NotificationAuthPrincipal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceUnitTest {

    @Mock
    private NotificationRepository notificationRepository;

    @InjectMocks
    private NotificationService notificationService;

    @Test
    void candidateCallerEnforcesOwnershipOnListByIdAndMarkRead() {
        NotificationAuthPrincipal candidateA = new NotificationAuthPrincipal("a@test.com", "CANDIDATE", 10L, false);
        Notification ownedByA = new Notification(10L, "a@test.com", "Title", "Message", "INTERVIEW_SCHEDULED");
        ownedByA.setId(1L);
        Notification ownedByB = new Notification(20L, "b@test.com", "Secret", "Message B", "STAGE_CHANGE");
        ownedByB.setId(2L);

        when(notificationRepository.findByRecipientEmailIgnoreCaseOrderByCreatedAtDesc("a@test.com"))
                .thenReturn(List.of(ownedByA));
        when(notificationRepository.findById(2L)).thenReturn(Optional.of(ownedByB));

        List<Notification> ownList = notificationService.getNotificationsForCaller(null, null, candidateA);
        assertThat(ownList).hasSize(1);

        assertThatThrownBy(() -> notificationService.getNotificationsForCaller(null, "b@test.com", candidateA))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> notificationService.getNotificationsForCaller(20L, null, candidateA))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> notificationService.getNotificationByIdForCaller(2L, candidateA))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> notificationService.markAsReadForCaller(2L, candidateA))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void staffCallerCanQueryFilteredNotificationsByEmail() {
        NotificationAuthPrincipal staff = new NotificationAuthPrincipal("hr@company.com", "HR", 2L, false);
        when(notificationRepository.findByRecipientEmailIgnoreCaseOrderByCreatedAtDesc("a@test.com"))
                .thenReturn(List.of());

        notificationService.getNotificationsForCaller(null, "a@test.com", staff);
        verify(notificationRepository).findByRecipientEmailIgnoreCaseOrderByCreatedAtDesc("a@test.com");
    }
}
