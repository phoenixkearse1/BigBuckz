package com.bigbuckz.dto;

public class SecurityQuestionResponse {

    private Short id;
    private String question;

    public SecurityQuestionResponse(
        Short id,
        String question
    ) {
        this.id = id;
        this.question = question;
    }

    public Short getId() {
        return id;
    }

    public String getQuestion() {
        return question;
    }
}
