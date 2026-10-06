package com.bigbuckz.service;

import com.bigbuckz.dto.SecurityAnswerRequest;
import com.bigbuckz.dto.SecurityQuestionResponse;
import com.bigbuckz.model.Role;
import com.bigbuckz.model.SecurityQuestion;
import com.bigbuckz.model.User;
import com.bigbuckz.model.UserSecurityAnswer;
import com.bigbuckz.repository.RoleRepository;
import com.bigbuckz.repository.SecurityQuestionRepository;
import com.bigbuckz.repository.UserRepository;
import com.bigbuckz.repository.UserSecurityAnswerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordService passwordService;
    private final PasswordHistoryService passwordHistoryService;
    private final UsernameService usernameService;
    private final PasswordExpirationService passwordExpirationService;
    private final SecurityQuestionRepository securityQuestionRepository;
    private final UserSecurityAnswerRepository userSecurityAnswerRepository;

    public UserService(
        UserRepository userRepository,
        RoleRepository roleRepository,
        PasswordService passwordService,
        PasswordHistoryService passwordHistoryService,
        UsernameService usernameService,
        PasswordExpirationService passwordExpirationService,
        SecurityQuestionRepository securityQuestionRepository,
        UserSecurityAnswerRepository userSecurityAnswerRepository
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordService = passwordService;
        this.passwordHistoryService = passwordHistoryService;
        this.usernameService = usernameService;
        this.passwordExpirationService = passwordExpirationService;
        this.securityQuestionRepository = securityQuestionRepository;
        this.userSecurityAnswerRepository = userSecurityAnswerRepository;
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public User getUserById(Long id) {
        return userRepository.findById(id)
            .orElseThrow(() ->
                new IllegalArgumentException("User not found.")
            );
    }

    public User getUserByUsername(String username) {
        return userRepository.findByUsername(username)
            .orElseThrow(() ->
                new IllegalArgumentException("User not found.")
            );
    }

    @Transactional
    public User createUser(
        String firstName,
        String lastName,
        String email,
        String address,
        LocalDate dateOfBirth,
        String rawPassword,
        String roleName
    ) {
        return createUser(
            firstName,
            lastName,
            email,
            address,
            dateOfBirth,
            rawPassword,
            roleName,
            null
        );
    }

    @Transactional
    public User createUser(
        String firstName,
        String lastName,
        String email,
        String address,
        LocalDate dateOfBirth,
        String rawPassword,
        String roleName,
        List<SecurityAnswerRequest> securityAnswers
    ) {
        if (!passwordService.isValidPassword(rawPassword)) {
            throw new IllegalArgumentException(
                "Password must be at least 8 characters, start with a letter, " +
                "and contain a letter, number, and special character."
            );
        }

        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException(
                "A user with this email already exists."
            );
        }

        String username = usernameService.generateUsername(
            firstName,
            lastName,
            LocalDate.now()
        );

        if (userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException(
                "Generated username already exists."
            );
        }

        Role role = roleRepository.findByName(roleName.toUpperCase())
            .orElseThrow(() ->
                new IllegalArgumentException("Invalid role.")
            );

        String passwordHash =
            passwordService.hashPassword(rawPassword);

        OffsetDateTime now = OffsetDateTime.now();

        User user = new User();
        user.setUsername(username);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setAddress(address);
        user.setDateOfBirth(dateOfBirth);
        user.setPasswordHash(passwordHash);
        user.setRole(role);
        user.setAccountStatus("ACTIVE");
        user.setFailedLoginAttempts((short) 0);
        user.setPasswordCreatedAt(now);
        user.setPasswordExpiresAt(
            passwordExpirationService.calculateExpirationDate(now)
        );

        User savedUser = userRepository.save(user);

        passwordHistoryService.savePasswordHistory(
            savedUser,
            passwordHash
        );

        if (securityAnswers != null && !securityAnswers.isEmpty()) {
            saveSecurityAnswers(savedUser, securityAnswers);
        }

        return savedUser;
    }

    public List<SecurityQuestionResponse> getAllSecurityQuestions() {
        return securityQuestionRepository.findAll()
            .stream()
            .map(question -> new SecurityQuestionResponse(
                question.getId(),
                question.getQuestion()
            ))
            .toList();
    }

    private void saveSecurityAnswers(
        User user,
        List<SecurityAnswerRequest> securityAnswers
    ) {
        List<SecurityQuestion> questions =
            securityQuestionRepository.findAll();

        if (securityAnswers.size() != questions.size()) {
            throw new IllegalArgumentException(
                "All security questions must be answered."
            );
        }

        for (SecurityQuestion question : questions) {
            SecurityAnswerRequest submitted =
                securityAnswers.stream()
                    .filter(answer ->
                        answer.getSecurityQuestionId() != null &&
                        answer.getSecurityQuestionId().equals(question.getId())
                    )
                    .findFirst()
                    .orElseThrow(() ->
                        new IllegalArgumentException(
                            "All security questions must be answered."
                        )
                    );

            String normalizedAnswer =
                submitted.getAnswer() == null
                    ? ""
                    : submitted.getAnswer().trim().toLowerCase();

            if (normalizedAnswer.isBlank()) {
                throw new IllegalArgumentException(
                    "Security answers cannot be blank."
                );
            }

            UserSecurityAnswer answer =
                new UserSecurityAnswer();
            answer.setUser(user);
            answer.setSecurityQuestion(question);
            answer.setAnswerHash(
                passwordService.hashPassword(normalizedAnswer)
            );

            userSecurityAnswerRepository.save(answer);
        }
    }

    @Transactional
    public User updateUser(
        Long userId,
        String firstName,
        String lastName,
        String email,
        String address,
        LocalDate dateOfBirth,
        String roleName
    ) {
        User user = getUserById(userId);

        if (
            !user.getEmail().equalsIgnoreCase(email) &&
            userRepository.existsByEmail(email)
        ) {
            throw new IllegalArgumentException(
                "A user with this email already exists."
            );
        }

        Role role = roleRepository.findByName(roleName.toUpperCase())
            .orElseThrow(() ->
                new IllegalArgumentException("Invalid role.")
            );

        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setAddress(address);
        user.setDateOfBirth(dateOfBirth);
        user.setRole(role);

        return userRepository.save(user);
    }

    @Transactional
    public User activateUser(Long userId) {
        User user = getUserById(userId);

        user.setAccountStatus("ACTIVE");
        user.setSuspensionStart(null);
        user.setSuspensionEnd(null);
        user.setFailedLoginAttempts((short) 0);

        return userRepository.save(user);
    }

    @Transactional
    public User deactivateUser(Long userId) {
        User user = getUserById(userId);

        user.setAccountStatus("INACTIVE");

        return userRepository.save(user);
    }

    @Transactional
    public User suspendUser(
        Long userId,
        OffsetDateTime suspensionStart,
        OffsetDateTime suspensionEnd
    ) {
        if (
            suspensionStart != null &&
            suspensionEnd != null &&
            suspensionEnd.isBefore(suspensionStart)
        ) {
            throw new IllegalArgumentException(
                "Suspension end date cannot be before the start date."
            );
        }

        User user = getUserById(userId);

        user.setAccountStatus("SUSPENDED");
        user.setSuspensionStart(suspensionStart);
        user.setSuspensionEnd(suspensionEnd);

        return userRepository.save(user);
    }

    @Transactional
    public User changePassword(
        Long userId,
        String newPassword
    ) {
        User user = getUserById(userId);

        if (!passwordService.isValidPassword(newPassword)) {
            throw new IllegalArgumentException(
                "Password does not meet the required rules."
            );
        }

        if (
            passwordService.matches(
                newPassword,
                user.getPasswordHash()
            )
        ) {
            throw new IllegalArgumentException(
                "New password cannot match the current password."
            );
        }

        if (
            passwordHistoryService.hasBeenUsedBefore(
                user,
                newPassword
            )
        ) {
            throw new IllegalArgumentException(
                "A previously used password cannot be reused."
            );
        }

        String newPasswordHash =
            passwordService.hashPassword(newPassword);

        user.setPasswordHash(newPasswordHash);
        OffsetDateTime now = OffsetDateTime.now();

        user.setPasswordCreatedAt(now);
        user.setPasswordExpiresAt(
            passwordExpirationService.calculateExpirationDate(now)
        );

        User savedUser = userRepository.save(user);

        passwordHistoryService.savePasswordHistory(
            savedUser,
            newPasswordHash
        );

        return savedUser;
    }

    @Transactional
    public User updateProfileImage(
        Long userId,
        String profileImageUrl
    ) {
        User user = getUserById(userId);

        user.setProfileImageUrl(
            profileImageUrl
        );

        return userRepository.save(user);
    }
}
