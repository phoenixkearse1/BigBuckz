-- BigBuckz Sprint 1 Seed Data
-- Target database: PostgreSQL / Supabase
-- Run database/schema.sql before this file.
--
-- Test credentials (development/testing only):
-- ADMIN      aadmin0926      Admin123!
-- MANAGER    mmanager0926    Manager123!
-- ACCOUNTANT aaccountant0926 Accountant123!
-- INACTIVE   iinactive0926   Inactive123!
-- SUSPENDED ssuspended0926  Suspended123!
-- EXPIRED    eexpired0926    Expired123!
--
-- Passwords below are stored as BCrypt hashes, never plain text.

BEGIN;

INSERT INTO roles (name)
VALUES
    ('ADMIN'),
    ('MANAGER'),
    ('ACCOUNTANT')
ON CONFLICT (name) DO NOTHING;

INSERT INTO security_questions (question)
VALUES
    ('What was the name of your first pet?'),
    ('What city were you born in?'),
    ('What was the name of your elementary school?')
ON CONFLICT (question) DO NOTHING;

INSERT INTO users (
    username, first_name, last_name, email, address, date_of_birth,
    password_hash, profile_image_url, role_id, account_status,
    failed_login_attempts, password_created_at, password_expires_at,
    suspension_start, suspension_end, created_at, updated_at
)
VALUES
(
    'aadmin0926', 'Alice', 'Admin', 'alice.admin@bigbuckz.test',
    '100 Admin Way, Atlanta, GA', DATE '1990-01-15',
    '$2y$10$2UgnCeWF.UgOllMPJwUC6.339.0kIvU7N9VFnu8uR.7ANo9F2bSaq',
    NULL,
    (SELECT id FROM roles WHERE name = 'ADMIN'),
    'ACTIVE', 0,
    TIMESTAMPTZ '2026-09-01 09:00:00-04',
    TIMESTAMPTZ '2026-12-01 09:00:00-05',
    NULL, NULL,
    TIMESTAMPTZ '2026-09-01 09:00:00-04',
    TIMESTAMPTZ '2026-09-01 09:00:00-04'
),
(
    'mmanager0926', 'Manny', 'Manager', 'manny.manager@bigbuckz.test',
    '200 Manager Lane, Atlanta, GA', DATE '1988-05-20',
    '$2y$10$95KpLrUc0q38xdSSI0USReUDudbhomlB3h6gy98HDzd7/YagGe7o2',
    NULL,
    (SELECT id FROM roles WHERE name = 'MANAGER'),
    'ACTIVE', 0,
    TIMESTAMPTZ '2026-09-02 09:00:00-04',
    TIMESTAMPTZ '2026-12-02 09:00:00-05',
    NULL, NULL,
    TIMESTAMPTZ '2026-09-02 09:00:00-04',
    TIMESTAMPTZ '2026-09-02 09:00:00-04'
),
(
    'aaccountant0926', 'Amy', 'Accountant', 'amy.accountant@bigbuckz.test',
    '300 Accountant Drive, Atlanta, GA', DATE '1995-08-09',
    '$2y$10$/717YaThWxmv2/yEchcw7uEEkuYxlzYAJemIuRnrDv2NPeyWrZ.oq',
    NULL,
    (SELECT id FROM roles WHERE name = 'ACCOUNTANT'),
    'ACTIVE', 0,
    TIMESTAMPTZ '2026-09-03 09:00:00-04',
    TIMESTAMPTZ '2026-12-03 09:00:00-05',
    NULL, NULL,
    TIMESTAMPTZ '2026-09-03 09:00:00-04',
    TIMESTAMPTZ '2026-09-03 09:00:00-04'
),
(
    'iinactive0926', 'Ivy', 'Inactive', 'ivy.inactive@bigbuckz.test',
    '400 Inactive Court, Atlanta, GA', DATE '1992-03-11',
    '$2y$10$B6pifIv6xAiJe4UEFfpg9OtzGK4nBciQLuqbY4KZsKcVWAEqHSvkS',
    NULL,
    (SELECT id FROM roles WHERE name = 'ACCOUNTANT'),
    'INACTIVE', 0,
    TIMESTAMPTZ '2026-09-04 09:00:00-04',
    TIMESTAMPTZ '2026-12-04 09:00:00-05',
    NULL, NULL,
    TIMESTAMPTZ '2026-09-04 09:00:00-04',
    TIMESTAMPTZ '2026-09-04 09:00:00-04'
),
(
    'ssuspended0926', 'Sam', 'Suspended', 'sam.suspended@bigbuckz.test',
    '500 Suspended Street, Atlanta, GA', DATE '1987-12-02',
    '$2y$10$RHt3FZe5dzC3ODYRkOvht.txnFjRJVyUIU00ZKTJwFtG.0GqjVRIe',
    NULL,
    (SELECT id FROM roles WHERE name = 'ACCOUNTANT'),
    'SUSPENDED', 3,
    TIMESTAMPTZ '2026-09-05 09:00:00-04',
    TIMESTAMPTZ '2026-12-05 09:00:00-05',
    TIMESTAMPTZ '2026-09-20 00:00:00-04',
    TIMESTAMPTZ '2026-10-20 23:59:59-04',
    TIMESTAMPTZ '2026-09-05 09:00:00-04',
    TIMESTAMPTZ '2026-09-20 00:00:00-04'
),
(
    'eexpired0926', 'Eddie', 'Expired', 'eddie.expired@bigbuckz.test',
    '600 Expired Avenue, Atlanta, GA', DATE '1991-06-14',
    '$2y$10$8xrrHGiJSCYIxOac0D6OPe6cZbykBxZeggn9wATY.TCkcoFyPTxTm',
    NULL,
    (SELECT id FROM roles WHERE name = 'MANAGER'),
    'ACTIVE', 0,
    TIMESTAMPTZ '2026-06-01 09:00:00-04',
    TIMESTAMPTZ '2026-09-01 09:00:00-04',
    NULL, NULL,
    TIMESTAMPTZ '2026-09-06 09:00:00-04',
    TIMESTAMPTZ '2026-09-06 09:00:00-04'
)
ON CONFLICT (username) DO NOTHING;

INSERT INTO user_requests (
    first_name, last_name, email, address, date_of_birth, request_status, created_at, reviewed_at
)
SELECT
    'Penny', 'Pending', 'penny.pending@bigbuckz.test',
    '700 Pending Place, Atlanta, GA', DATE '1998-10-10',
    'PENDING', TIMESTAMPTZ '2026-09-29 10:00:00-04', NULL
WHERE NOT EXISTS (
    SELECT 1 FROM user_requests WHERE email = 'penny.pending@bigbuckz.test' AND request_status = 'PENDING'
);

-- Seed current password hashes into password history so password reuse can be tested.
INSERT INTO password_history (user_id, password_hash, created_at)
SELECT u.id, u.password_hash, u.password_created_at
FROM users u
WHERE u.username IN (
    'aadmin0926', 'mmanager0926', 'aaccountant0926',
    'iinactive0926', 'ssuspended0926', 'eexpired0926'
)
AND NOT EXISTS (
    SELECT 1
    FROM password_history ph
    WHERE ph.user_id = u.id AND ph.password_hash = u.password_hash
);

-- Security-answer seed values are test-only BCrypt hashes.
-- Alice Admin answers:
--   first pet -> Blue123!
--   birth city -> Atlanta123!
-- Amy Accountant answer:
--   elementary school -> Buckz123!
INSERT INTO user_security_answers (user_id, security_question_id, answer_hash)
SELECT u.id, q.id, '$2y$10$mx1yPALZheHOkx1ycjt8nerrpbuZGHact0af0DR59XPO0yByxlZ2i'
FROM users u
JOIN security_questions q ON q.question = 'What was the name of your first pet?'
WHERE u.username = 'aadmin0926'
ON CONFLICT (user_id, security_question_id) DO NOTHING;

INSERT INTO user_security_answers (user_id, security_question_id, answer_hash)
SELECT u.id, q.id, '$2y$10$a1nsbeF5Cyzf5OztcspEsOY.qtwoPgYayU.i3GRkYk9lcxvQhaFoi'
FROM users u
JOIN security_questions q ON q.question = 'What city were you born in?'
WHERE u.username = 'aadmin0926'
ON CONFLICT (user_id, security_question_id) DO NOTHING;

INSERT INTO user_security_answers (user_id, security_question_id, answer_hash)
SELECT u.id, q.id, '$2y$10$ZA4WFNImVGx4j4UhaBYfbOjz5DiJI8c3EPJCdiHBu8z3TsTa4RkaO'
FROM users u
JOIN security_questions q ON q.question = 'What was the name of your elementary school?'
WHERE u.username = 'aaccountant0926'
ON CONFLICT (user_id, security_question_id) DO NOTHING;

-- Example audit records for testing reports/history.
INSERT INTO login_attempts (user_id, attempted_at, successful, failure_reason)
SELECT id, TIMESTAMPTZ '2026-09-29 08:00:00-04', TRUE, NULL
FROM users
WHERE username = 'aadmin0926'
AND NOT EXISTS (
    SELECT 1 FROM login_attempts la
    WHERE la.user_id = users.id AND la.attempted_at = TIMESTAMPTZ '2026-09-29 08:00:00-04'
);

INSERT INTO email_log (user_id, email_type, recipient_email, subject, sent_at, delivery_status)
SELECT id, 'PASSWORD_EXPIRATION', email,
       'BigBuckz password expiration notice',
       TIMESTAMPTZ '2026-08-29 09:00:00-04', 'SENT'
FROM users
WHERE username = 'eexpired0926'
AND NOT EXISTS (
    SELECT 1 FROM email_log el
    WHERE el.user_id = users.id
      AND el.email_type = 'PASSWORD_EXPIRATION'
      AND el.sent_at = TIMESTAMPTZ '2026-08-29 09:00:00-04'
);

COMMIT;
