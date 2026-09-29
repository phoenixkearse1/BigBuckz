# Sprint 1 API and Data Contract

## User Roles
- ADMIN
- MANAGER
- ACCOUNTANT

## Account Statuses
- PENDING
- ACTIVE
- INACTIVE
- SUSPENDED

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

## Request Statuses
- PENDING
- APPROVED
- REJECTED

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

## Core API Endpoints

### Login
POST /api/auth/login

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

### New User Request
POST /api/user-requests

### Forgot Password
POST /api/auth/forgot-password

### Admin - Get All Users
GET /api/admin/users

### Admin - Create User
POST /api/admin/users

### Admin - Update User
PUT /api/admin/users/{id}

### Admin - Approve User Request
POST /api/admin/user-requests/{id}/approve

### Admin - Reject User Request
POST /api/admin/user-requests/{id}/reject

### Admin - Suspend User
POST /api/admin/users/{id}/suspend

### Admin - Activate User
POST /api/admin/users/{id}/activate

### Admin - Deactivate User
POST /api/admin/users/{id}/deactivate