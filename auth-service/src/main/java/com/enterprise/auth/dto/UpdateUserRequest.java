package com.enterprise.auth.dto;

import com.enterprise.auth.entity.Role;
import jakarta.validation.constraints.Size;

public class UpdateUserRequest {

    private String name;
    private Role role;
    private String department;

    @Size(min = 6, message = "Password must be at least 6 characters")
    private String password;

    private Boolean active;

    public UpdateUserRequest() {}

    public UpdateUserRequest(String name, Role role, String department, String password) {
        this.name = name;
        this.role = role;
        this.department = department;
        this.password = password;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}
