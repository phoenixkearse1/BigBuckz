# BigBuckz Demo Test Evidence / Step Recorder

Use this file as the presentation evidence checklist. Record the test date/time and capture a screenshot or screen recording for each major flow.

## Before Testing

- Open the hosted frontend.
- Wake the Render backend several minutes before the demo.
- Open Supabase in a second tab so database writes can be verified.
- Start Windows Steps Recorder (`psr.exe`) if available, or use Snipping Tool screen recording.
- Save evidence with clear names such as `01-login.png`, `02-create-user.png`, and `03-database-user-row.png`.

## Evidence Checklist

| # | Test | Steps | Expected Result | Evidence |
|---|---|---|---|---|
| 1 | Admin Login | Enter valid ADMIN credentials and sign in | Dashboard loads with authenticated user | |
| 2 | New User Link | From login click **New User? Click Here** | Account request page loads | |
| 3 | Account Request | Complete all required fields and submit | Success message + new PENDING database row | |
| 4 | Approve Request | Admin opens Pending Requests, selects role, approves | User created and request becomes APPROVED | |
| 5 | Reject Request | Reject a disposable request | Request becomes REJECTED | |
| 6 | Create User | Admin creates user with role/security questions | Generated username + users row | |
| 7 | Edit User | Click blue **Edit** action and update user | Changes persist after refresh | |
| 8 | Activate / Deactivate | Change user status | UI and database status match | |
| 9 | Suspension | Set suspension dates | User status/dates persist | |
| 10 | Failed Login Lock | Enter bad password three times for test user | User becomes suspended | |
| 11 | Forgot Password | Enter email + user ID, answer questions, reset | Password changes and old password cannot be reused | |
| 12 | Profile Picture | Upload image and refresh/re-login | Image persists via Supabase Storage | |
| 13 | Email | Pick subject, enter message, send | Loading animation + email arrives + email_log row | |
| 14 | All Users Report | Apply filters and use Download / Print PDF | Filtered live database data is printable as PDF | |
| 15 | Expired Passwords | Apply report filter | Only expired users display | |
| 16 | Expiring Soon | Open warning-window report | Users in password warning window display | |
| 17 | Access Requests Report | Filter by status | Request history displays from backend/database | |
| 18 | Manager/Accountant Authorization | Sign in with non-admin role and attempt admin area | Admin-only access is blocked | |
| 19 | Database Error Message | Trigger a required-field validation | Message resolves through error_messages table | |

## Database Evidence Queries

### Latest users
```sql
SELECT id, username, first_name, last_name, email, account_status, created_at
FROM users
ORDER BY created_at DESC;
```

### Requests
```sql
SELECT id, first_name, last_name, email, request_status, created_at, reviewed_at
FROM user_requests
ORDER BY created_at DESC;
```

### Login attempts
```sql
SELECT *
FROM login_attempts
ORDER BY attempted_at DESC;
```

### Email log
```sql
SELECT id, email_type, recipient_email, subject, sent_at, delivery_status
FROM email_log
ORDER BY sent_at DESC;
```

### Error-message table
```sql
SELECT message_code, message_text, active
FROM error_messages
ORDER BY message_code;
```

## Presentation Note

Keep the screen recorder/evidence running while testing. If a live step takes too long during the presentation, use the captured evidence and corresponding Supabase row to prove the feature was tested end to end.
