package com.enterprise.notification.dto;

import com.enterprise.notification.entity.Notification;

public class StatusNotificationResponse {

    private Notification notification;
    private boolean emailSent;

    public StatusNotificationResponse() {}

    public StatusNotificationResponse(Notification notification, boolean emailSent) {
        this.notification = notification;
        this.emailSent = emailSent;
    }

    public Notification getNotification() { return notification; }
    public void setNotification(Notification notification) { this.notification = notification; }

    public boolean isEmailSent() { return emailSent; }
    public void setEmailSent(boolean emailSent) { this.emailSent = emailSent; }
}
