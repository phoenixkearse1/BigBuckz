# Sprint 1 API and Data Contract

## Purpose
This document defines the shared Sprint 1 data and API contract for the BigBuckz user-interface/login module. Database, backend, and frontend work should use the same field names, role values, statuses, and endpoint conventions defined here.

## User Roles
- ADMIN
- MANAGER
- ACCOUNTANT

## Account Statuses
- PENDING
- ACTIVE
- INACTIVE
- SUSPENDED

## Request Statuses
- PENDING
- APPROVED
- REJECTED

## User Fields
- id
- username
- firstName
- lastName
- email
- address
- dateOfBirth
- passwordHash
- profileImageUrl
- role
- accountStatus
- failedLoginAttempts
- passwordCreatedAt
- passwordExpiresAt
- suspensionStart
- suspensionEnd
- createdAt
- updatedAt

## User Request Fields
- id
- firstName
- lastName
- email
- address
- dateOfBirth
- requestStatus
- createdAt
- reviewedAt

## Security Question Fields
- id
- question

## User Security Answer Fields
- id
- userId
- securityQuestionId
- answerHash

## Password History Fields
- id
- userId
- passwordHash
- createdAt

## Optional Audit/Support Tables
These are implementation additions that support traceability but are not explicitly named as separate tables in the Sprint 1 feature list.

### Login Attempt Fields
- id
- userId
- attemptedAt
- successful
- failureReason

### Email Log Fields
- id
- userId
- emailType
- recipientEmail
- subject
- sentAt
- deliveryStatus

## Username Generation Rule
Username is automatically generated when an account is created.

Format:
`[first initial][full last name][MMYY]`

Example:
John Smith created in September 2026 -> `jsmith0926`

Implementation rule:
- Username must be unique.
- If the generated username already exists, the backend/database team must agree on a deterministic uniqueness rule before implementation is finalized.

## Password Rules
- Minimum 8 characters.
- Must start with a letter.
- Must contain at least one letter.
- Must contain at least one number.
- Must contain at least one special character.
- Previously used passwords cannot be reused.
- Passwords must never be stored as plain text.
- Store only a secure one-way password hash in `passwordHash` and `password_history`.

## Failed Login Rule
- Increment `failedLoginAttempts` after an invalid password attempt.
- Maximum allowed failed attempts: 3.
- After the third failed attempt, set `accountStatus` to `SUSPENDED`.
- A successful login resets `failedLoginAttempts` to 0.

## Password Expiration
- Store `passwordCreatedAt`.
- Store `passwordExpiresAt`.
- Notify the user 3 days before `passwordExpiresAt`.
- The Sprint 1 requirements do not define the total password lifetime, so the expiration period must be confirmed before final implementation.

## User Request Approval Behavior
When an administrator approves a pending user request:
- Set `requestStatus` to `APPROVED`.
- Create the system user account.
- Assign the appropriate role.
- Generate the username using the required username format.
- Establish the account credentials/account setup process.
- Send the approved user an email containing a link to log in.

When an administrator rejects a pending request:
- Set `requestStatus` to `REJECTED`.
- Do not create an active system user account from that request.

The Sprint 1 requirements do not define the exact first-password setup method, so that flow must be agreed on before implementation is finalized.

## Core API Endpoints

### Login
`POST /api/auth/login`

Request:
- username
- password

Response:
- userId
- username
- firstName
- lastName
- role
- profileImageUrl
- accountStatus

Behavior:
- Reject login for invalid credentials.
- Track failed login attempts.
- Suspend the account after the third failed password attempt.
- Reset failed login attempts after a successful login.

### New User Request
`POST /api/user-requests`

Request:
- firstName
- lastName
- email
- address
- dateOfBirth

Behavior:
- Create a request with `PENDING` status.
- Notify the administrator that a new access request is waiting for review.

### Forgot Password - Verify User
`POST /api/auth/forgot-password`

Request:
- email
- userId

Response:
- userId
- securityQuestions

### Forgot Password - Verify Security Answers
`POST /api/auth/forgot-password/verify`

Request:
- userId
- securityAnswers

Response:
- verificationStatus

### Reset Password
`POST /api/auth/reset-password`

Request:
- userId
- newPassword

Behavior:
- Enforce the Sprint 1 password policy.
- Reject any password that appears in password history.
- Hash the new password before storing it.
- Update password history.
- Update password-created and password-expiration timestamps.

### Admin - Get All Users
`GET /api/admin/users`

### Admin - Create User
`POST /api/admin/users`

Behavior:
- Create a registered user account.
- Assign one of the supported roles.
- Generate a username using the required format.

### Admin - Update User
`PUT /api/admin/users/{id}`

### Admin - Approve User Request
`POST /api/admin/user-requests/{id}/approve`

Behavior:
- Mark request approved.
- Create the user account.
- Assign a role.
- Generate the username.
- Send the user an approval/login email.

### Admin - Reject User Request
`POST /api/admin/user-requests/{id}/reject`

### Admin - Suspend User
`POST /api/admin/users/{id}/suspend`

Request:
- suspensionStart
- suspensionEnd

### Admin - Activate User
`POST /api/admin/users/{id}/activate`

### Admin - Deactivate User
`POST /api/admin/users/{id}/deactivate`

### Admin - All Users Report
`GET /api/admin/reports/users`

Purpose:
- Return the user data required for the administrator's all-users report.

### Admin - Expired Password Report
`GET /api/admin/reports/expired-passwords`

Purpose:
- Return users whose passwords are expired.

### Admin - Send Email to User
`POST /api/admin/users/{id}/email`

Request:
- subject
- message

## Sprint 1 Database Scope
The initial Sprint 1 database schema should support at least these core tables:
- roles
- users
- user_requests
- security_questions
- user_security_answers
- password_history

Recommended support/audit tables:
- login_attempts
- email_log

## Open Decisions Before Final Implementation
- Confirm the password lifetime/expiration duration.
- Confirm the first-password/account-setup flow for approved requests.
- Confirm the username collision rule if two users generate the same required username.
- Confirm how many security questions must be answered during password recovery.
