-- VNPT eKYC checks a face photo instead of a video. FACE_VIDEO stays allowed for applications that
-- were already submitted with one. See docs/worker-verification.md.

ALTER TABLE worker_verification_documents
    DROP CHECK ck_worker_verification_documents_type,
    ADD CONSTRAINT ck_worker_verification_documents_type
        CHECK (document_type IN ('PROFILE_PHOTO', 'ID_CARD_FRONT', 'ID_CARD_BACK', 'PORTRAIT', 'FACE_VIDEO',
                                 'FACE_PHOTO', 'CERTIFICATE'));

ALTER TABLE worker_ekyc_checks
    DROP CHECK ck_worker_ekyc_checks_provider,
    ADD CONSTRAINT ck_worker_ekyc_checks_provider CHECK (provider IN ('FPT', 'VNPT', 'MOCK'));
