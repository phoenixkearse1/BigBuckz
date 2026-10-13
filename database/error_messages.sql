-- BigBuckz centralized UI/application error message table.
-- Run this in the Supabase SQL Editor before demonstrating database-backed messages.

CREATE TABLE IF NOT EXISTS error_messages (
    message_code VARCHAR(100) PRIMARY KEY,
    message_text VARCHAR(500) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO error_messages (message_code, message_text)
VALUES
    ('LOGIN_REQUIRED_FIELDS', 'Enter your username and password.'),
    ('ACCOUNT_REQUEST_REQUIRED_FIELDS', 'Complete all required fields before submitting the request.'),
    ('EMAIL_REQUIRED_FIELDS', 'Select a subject and enter a message.'),
    ('FORGOT_PASSWORD_REQUIRED_FIELDS', 'Enter the registered email address and user ID.'),
    ('RESET_PASSWORD_MISMATCH', 'The password confirmation does not match.'),
    ('APPROVAL_PASSWORD_REQUIRED', 'A temporary password is required to approve the request.'),
    ('SECURITY_QUESTIONS_REQUIRED', 'All security questions must be answered.'),
    ('GENERIC_REQUEST_FAILED', 'The request could not be completed. Please try again.')
ON CONFLICT (message_code)
DO UPDATE SET
    message_text = EXCLUDED.message_text,
    active = TRUE,
    updated_at = NOW();
