-- Sprint 3 API message additions. Apply after sprint3_journalizing_ledger.sql.
-- Deployment requires database-owner approval; this file does not run automatically.
-- Preserve existing wording and inactive flags. Review inactive entries separately.
INSERT INTO public.journal_error_messages(error_code,message,active) VALUES
 ('INVALID_REQUEST','Invalid request. Check the supplied values.',true),
 ('INVALID_FILTER','Invalid filter or pagination value.',true),
 ('FORBIDDEN','You do not have permission to perform this action.',true),
 ('NOT_FOUND','Journal, journal line or source document not found.',true),
 ('CONFLICT','The record changed or the requested operation is no longer allowed.',true),
 ('UNAVAILABLE','Unable to process the request. Please try again.',true),
 ('SELF_APPROVAL','A manager cannot approve a journal they created.',true),
 ('JRN011','Each account can appear only once in a journal entry. Combine amounts for the same account into one line.',true),
 ('ATTACHMENT_TYPE','Provide a valid PDF, Word, Excel, UTF-8 CSV, JPG or PNG source document.',true),
 ('ATTACHMENT_SIZE','Source documents must be no larger than 10 MiB.',true),
 ('STORAGE_UNAVAILABLE','Unable to access the source document. Please try again.',true),
 ('EMAIL_RECIPIENT','Select an active user with a valid email address.',true),
 ('EMAIL_UNAVAILABLE','Unable to confirm email delivery. Check before retrying.',true),
 ('CSRF_INVALID','Unable to verify this request. Refresh the page and try again.',true),
 ('AUTHENTICATION_REQUIRED','Sign in to continue.',true),
 ('SESSION_UNAVAILABLE','Unable to validate your session. Please try again.',true),
 ('UNSUPPORTED_MEDIA_TYPE','Use the supported content type for this request.',true),
 ('METHOD_NOT_ALLOWED','This request method is not supported.',true)
ON CONFLICT(error_code) DO NOTHING;
