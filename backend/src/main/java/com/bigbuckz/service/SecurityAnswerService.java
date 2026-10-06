package com.bigbuckz.service;

import com.bigbuckz.dto.SecurityAnswerRequest;
import com.bigbuckz.model.SecurityQuestion;
import com.bigbuckz.model.User;
import com.bigbuckz.model.UserSecurityAnswer;
import com.bigbuckz.repository.SecurityQuestionRepository;
import com.bigbuckz.repository.UserSecurityAnswerRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class SecurityAnswerService {

    private final SecurityQuestionRepository questionRepository;
    private final UserSecurityAnswerRepository answerRepository;
    private final PasswordService passwordService;

    public SecurityAnswerService(
        SecurityQuestionRepository questionRepository,
        UserSecurityAnswerRepository answerRepository,
        PasswordService passwordService
    ) {
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.passwordService = passwordService;
    }

    @Transactional
    public void saveSecurityAnswers(
        User user,
        List<SecurityAnswerRequest> answers
    ) {
        if (answers == null || answers.size() != 2) {
            throw new IllegalArgumentException(
                "Exactly two security questions are required."
            );
        }

        if (!answerRepository.findByUserId(user.getId()).isEmpty()) {
            throw new IllegalArgumentException(
                "Security questions are already configured."
            );
        }

        Set<Short> selectedQuestions = new HashSet<>();

        for (SecurityAnswerRequest submitted : answers) {

            if (submitted == null ||
                submitted.getSecurityQuestionId() == null ||
                submitted.getAnswer() == null ||
                submitted.getAnswer().isBlank()) {

                throw new IllegalArgumentException(
                    "Each security question requires an answer."
                );
            }

            Short questionId = submitted.getSecurityQuestionId();

            if (!selectedQuestions.add(questionId)) {
                throw new IllegalArgumentException(
                    "Security questions must be different."
                );
            }

            SecurityQuestion question = questionRepository
                .findById(questionId)
                .orElseThrow(() ->
                    new IllegalArgumentException(
                        "Invalid security question."
                    )
                );

            UserSecurityAnswer securityAnswer =
                new UserSecurityAnswer();

            securityAnswer.setUser(user);
            securityAnswer.setSecurityQuestion(question);

            securityAnswer.setAnswerHash(
                passwordService.hashPassword(
                    submitted.getAnswer().trim()
                )
            );

            answerRepository.save(securityAnswer);
        }
    }
}