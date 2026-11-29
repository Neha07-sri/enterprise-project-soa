package com.enterprise.application.security;

public record CallerContext(String email, String role, Long userId, boolean internalService) {

    public boolean isCandidate() {
        return "CANDIDATE".equalsIgnoreCase(normalizedRole());
    }

    public boolean isStaff() {
        String r = normalizedRole();
        return "ADMIN".equals(r) || "HR_MANAGER".equals(r) || "HR".equals(r) || "RECRUITER".equals(r);
    }

    public boolean isInterviewer() {
        return "INTERVIEWER".equals(normalizedRole());
    }

    public String normalizedRole() {
        if (role == null) return "";
        String upper = role.trim().toUpperCase();
        return upper.startsWith("ROLE_") ? upper.substring(5) : upper;
    }
}
