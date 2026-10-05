package com.bigbuckz.dto;

import java.util.List;

public class VerifySecurityAnswersRequest {

    private Long userId;
    private List<SecurityAnswerRequest> answers;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;;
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
