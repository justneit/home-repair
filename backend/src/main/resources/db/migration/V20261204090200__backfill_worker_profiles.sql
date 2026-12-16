-- Workers registered before verification existed get a profile with status UNVERIFIED.
-- Their accounts (users rows) are not changed; they must submit a verification application.
INSERT INTO worker_profiles (user_id, verification_status, current_application_id, approved_at, created_at, updated_at)
SELECT u.id, 'UNVERIFIED', NULL, NULL, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
FROM users u
WHERE u.role = 'WORKER'
  AND NOT EXISTS (SELECT 1 FROM worker_profiles p WHERE p.user_id = u.id);
