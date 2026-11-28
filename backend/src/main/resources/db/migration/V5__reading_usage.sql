CREATE TABLE reading_usage (
    user_id UUID PRIMARY KEY,
    usage_date DATE NOT NULL,
    used_count INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT fk_reading_usage_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_reading_usage_count CHECK (used_count >= 0)
);
