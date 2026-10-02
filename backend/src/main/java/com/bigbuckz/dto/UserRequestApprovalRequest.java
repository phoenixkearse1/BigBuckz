package com.bigbuckz.dto;

public class UserRequestApprovalRequest {

    private String roleName;
    private String password;

    public String getRoleName() {
        return roleName;
    }

    public void setRoleName(String roleName) {
        this.roleName = roleName;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
