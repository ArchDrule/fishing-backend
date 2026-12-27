-- Keep V1-V3 unchanged. Existing catches without a photo/species remain readable.
-- Store photo bytes transactionally with metadata; no filesystem paths from clients.
ALTER TABLE catch_photos ADD COLUMN content bytea;
ALTER TABLE catch_photos ADD CONSTRAINT ck_catch_photo_content
    CHECK (content IS NULL OR (octet_length(content) = size_bytes
        AND size_bytes BETWEEN 1 AND 10485760
        AND content_type IN ('image/jpeg', 'image/png')));
-- Legacy metadata without binary content is not considered an uploaded photo.
CREATE UNIQUE INDEX ux_catch_photo_binary ON catch_photos (catch_id) WHERE content IS NOT NULL;
CREATE INDEX ix_catches_user_water_time ON catches (user_id, water_body_id, caught_at DESC)
    WHERE deleted_at IS NULL;

-- The returned modification time should represent the actual write rather than
-- transaction start (important when the transaction also saves a photo).
CREATE FUNCTION set_catch_updated_at() RETURNS trigger AS $$
BEGIN
    NEW.updated_at = clock_timestamp();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;
DROP TRIGGER trg_catches_updated_at ON catches;
CREATE TRIGGER trg_catches_updated_at BEFORE UPDATE ON catches
    FOR EACH ROW EXECUTE FUNCTION set_catch_updated_at();
