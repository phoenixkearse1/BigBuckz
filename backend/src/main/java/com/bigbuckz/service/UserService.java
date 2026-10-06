package com.bigbuckz.service;

import com.bigbuckz.model.Role;
import com.bigbuckz.model.User;
import com.bigbuckz.repository.RoleRepository;
import com.bigbuckz.repository.UserRepository;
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
    private final AccountSetupService accountSetupService;

    public UserService(
        UserRepository userRepository,
        RoleRepository roleRepository,
        PasswordService passwordService,
        PasswordHistoryService passwordHistoryService,
        UsernameService usernameService,
        PasswordExpirationService passwordExpirationService,
        AccountSetupService accountSetupService
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordService = passwordService;
        this.passwordHistoryService = passwordHistoryService;
        this.usernameService = usernameService;
        this.passwordExpirationService = passwordExpirationService;
        this.accountSetupService = accountSetupService;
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

        return savedUser;
    }

    @Transactional
    public User createUserPendingSetup(
        String firstName,
        String lastName,
        String email,
        String address,
        LocalDate dateOfBirth,
        String rawPassword,
        String roleName
    ) {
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

        if (!passwordService.isValidPassword(rawPassword)) {
            throw new IllegalArgumentException(
              "Generated password does not meet the required rules."
            );
        }

        OffsetDateTime now = OffsetDateTime.now();

        User user = new User();
        user.setUsername(username);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setEmail(email);
        user.setAddress(address);
        user.setDateOfBirth(dateOfBirth);
        user.setPasswordHash(
            passwordService.hashPassword(rawPassword)
        );
        user.setRole(role);
        user.setAccountStatus("PENDING");
        user.setFailedLoginAttempts((short) 0);
        user.setPasswordCreatedAt(now);
        user.setPasswordExpiresAt(null);

        return userRepository.save(user);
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

        // Pending users must complete account setup first.
        if ("PENDING".equalsIgnoreCase(user.getAccountStatus())) {
            throw new IllegalArgumentException(
             "This user must complete account setup before activation."
            );
        }

        user.setAccountStatus("ACTIVE");
        user.setSuspensionStart(null);
        user.setSuspensionEnd(null);
        user.setSuspensionReason(null);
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
        if (suspensionStart == null || suspensionEnd == null) {
        throw new IllegalArgumentException(
            "Both suspension dates are required."
        );
    }

    OffsetDateTime now = OffsetDateTime.now();

    if (suspensionEnd.isBefore(suspensionStart)) {
        throw new IllegalArgumentException(
            "Suspension end date cannot be before the start date."
        );
    }

    if (suspensionEnd.isBefore(now)) {
        throw new IllegalArgumentException(
            "Suspension end date cannot be in the past."
        );
    }

    User user = getUserById(userId);

    // Don't override security lockouts or inactive accounts.
    if ("INACTIVE".equalsIgnoreCase(user.getAccountStatus())
        || "PENDING".equalsIgnoreCase(user.getAccountStatus())
        || ("SUSPENDED".equalsIgnoreCase(user.getAccountStatus())
            && !"ADMIN".equals(user.getSuspensionReason()))) {
        throw new IllegalArgumentException(
            "This account cannot be scheduled for suspension."
        );
    }

    user.setSuspensionStart(suspensionStart);
    user.setSuspensionEnd(suspensionEnd);
    user.setSuspensionReason("ADMIN");

    if (!suspensionStart.isAfter(now)) {
        user.setAccountStatus("SUSPENDED");
    } else {
        user.setAccountStatus("ACTIVE");
    }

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
