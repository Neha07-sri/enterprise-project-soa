package com.enterprise.notification.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public class EmailOtpRequest {

    @NotBlank(message = "Recipient email is required")
    @Email(message = "Invalid recipient email format")
    private String email;

    private String recipientName;

    @NotBlank(message = "OTP code is required")
    @Pattern(regexp = "^\\d{6}$", message = "OTP must be a 6-digit numeric code")
    private String otp;

    @Min(value = 1, message = "Expiry minutes must be positive")
    private int expiryMinutes = 5;

    public EmailOtpRequest() {}

    public EmailOtpRequest(String email, String recipientName, String otp, int expiryMinutes) {
        this.email = email;
        this.recipientName = recipientName;
        this.otp = otp;
        this.expiryMinutes = expiryMinutes;
    }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getRecipientName() { return recipientName; }
    public void setRecipientName(String recipientName) { this.recipientName = recipientName; }

    public String getOtp() { return otp; }
    public void setOtp(String otp) { this.otp = otp; }

    public int getExpiryMinutes() { return expiryMinutes; }
    public void setExpiryMinutes(int expiryMinutes) { this.expiryMinutes = expiryMinutes; }
}
