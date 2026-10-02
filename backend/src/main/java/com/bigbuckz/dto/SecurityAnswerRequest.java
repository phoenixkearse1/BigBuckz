package com.bigbuckz.dto;

public class SecurityAnswerRequest {

    private Short securityQuestionId;
    private String answer;

    public Short getSecurityQuestionId() {
        return securityQuestionId;
    }

    public void setSecurityQuestionId(
        Short securityQuestionId
    ) {
        this.securityQuestionId =
            securityQuestionId;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }
}
