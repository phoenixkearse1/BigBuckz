package com.bigbuckz.dto;

import java.util.List;

public class VerifySecurityAnswersRequest {

    private String username;
    private List<SecurityAnswerRequest> answers;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public List<SecurityAnswerRequest> getAnswers() {
        return answers;
    }

    public void setAnswers(
        List<SecurityAnswerRequest> answers
    ) {
        this.answers = answers;
    }
}
