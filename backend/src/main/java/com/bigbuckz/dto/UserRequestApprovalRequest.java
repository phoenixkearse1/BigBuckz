package com.bigbuckz.dto;

import java.util.List;

public class UserRequestApprovalRequest {

    private String roleName;
    private String password;
    private List<SecurityAnswerRequest> securityAnswers;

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

    public List<SecurityAnswerRequest> getSecurityAnswers() {
        return securityAnswers;
    }

    public void setSecurityAnswers(List<SecurityAnswerRequest> securityAnswers) {
        this.securityAnswers = securityAnswers;
    }
}
