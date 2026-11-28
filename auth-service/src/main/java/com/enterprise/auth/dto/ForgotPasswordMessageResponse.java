package com.enterprise.auth.dto;

public class ForgotPasswordMessageResponse {
    private String message;
    private int cooldownSeconds;

    public ForgotPasswordMessageResponse() {}

    public ForgotPasswordMessageResponse(String message, int cooldownSeconds) {
        this.message = message;
        this.cooldownSeconds = cooldownSeconds;
    }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public int getCooldownSeconds() { return cooldownSeconds; }
    public void setCooldownSeconds(int cooldownSeconds) { this.cooldownSeconds = cooldownSeconds; }
}
