package com.enterprise.auth.dto;

public class VerifyOtpResponse {
    private String message;
    private String resetToken;
    private long expiresInSeconds;

    public VerifyOtpResponse() {}

    public VerifyOtpResponse(String message, String resetToken, long expiresInSeconds) {
        this.message = message;
        this.resetToken = resetToken;
        this.expiresInSeconds = expiresInSeconds;
    }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getResetToken() { return resetToken; }
    public void setResetToken(String resetToken) { this.resetToken = resetToken; }

    public long getExpiresInSeconds() { return expiresInSeconds; }
    public void setExpiresInSeconds(long expiresInSeconds) { this.expiresInSeconds = expiresInSeconds; }
}
