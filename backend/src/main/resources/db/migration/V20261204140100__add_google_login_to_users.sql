-- "Sign in with Google" for customers.
-- google_subject is Google's stable account id ("sub" claim). Accounts created through Google have
-- no password, so password_hash becomes nullable; password login simply fails for them.
ALTER TABLE users
    MODIFY password_hash VARCHAR(255) NULL,
    ADD COLUMN google_subject VARCHAR(255) NULL AFTER password_hash,
    ADD CONSTRAINT uk_users_google_subject UNIQUE (google_subject);
