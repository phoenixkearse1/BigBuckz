-- Safe post-Sprint-3 catalog installation.
-- No account, journal or ledger data is altered.
-- Existing customized/inactive messages are preserved.
INSERT INTO public.journal_error_messages (error_code, message, active)
VALUES (
  'JRN011',
  'Each account can appear only once in a journal entry. Combine amounts for the same account into one line.',
  true
)
ON CONFLICT (error_code) DO NOTHING;

-- Expect one row (whether newly installed or already present).
SELECT error_code, message, active
FROM public.journal_error_messages
WHERE error_code = 'JRN011';
