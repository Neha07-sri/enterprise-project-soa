package com.enterprise.notification.security;

/**
 * Verified caller identity resolved from a Bearer JWT or trusted internal microservice key.
 */
public record NotificationAuthPrincipal(
        String email,
        String role,
        Long userId,
        boolean internalService
) {
    public boolean isCandidate() {
        if (role == null) {
            return false;
        }
        String normalized = role.toUpperCase();
        return "CANDIDATE".equals(normalized) || "ROLE_CANDIDATE".equals(normalized);
    }

    public boolean isStaff() {
        if (role == null) {
            return false;
        }
        String normalized = role.toUpperCase().replace("ROLE_", "");
        return "ADMIN".equals(normalized)
                || "HR".equals(normalized)
                || "HR_MANAGER".equals(normalized)
                || "RECRUITER".equals(normalized)
                || "INTERVIEWER".equals(normalized);
    }
}
