-- Distinguish genuine user uploads from system-created default placeholder rows.
-- Existing item_images rows were all created by user uploads, so they inherit
-- USER_UPLOAD and remain eligible for matching without a data rewrite.
-- A NONE origin is represented by the absence of a display image row and is
-- derived in report responses rather than stored.

ALTER TABLE item_images
    ADD COLUMN image_origin VARCHAR(20) NOT NULL DEFAULT 'USER_UPLOAD' AFTER uploaded_by,
    ADD KEY ix_item_images_report_origin (report_id, image_origin, uploaded_at),
    ADD CONSTRAINT chk_item_image_origin
        CHECK (image_origin IN ('USER_UPLOAD', 'DEFAULT'));
