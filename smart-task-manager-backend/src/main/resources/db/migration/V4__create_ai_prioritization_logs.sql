-- V4: Create ai_prioritization_logs table
CREATE TABLE ai_prioritization_logs (
    id             UUID             PRIMARY KEY DEFAULT gen_random_uuid(),
    task_id        UUID             NOT NULL REFERENCES tasks(id) ON DELETE CASCADE,
    user_id        UUID             NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    input_snapshot JSONB            NOT NULL,
    score_output   DOUBLE PRECISION NOT NULL,
    reasoning      TEXT,
    model_version  VARCHAR(100)     NOT NULL,
    triggered_at   TIMESTAMPTZ      NOT NULL DEFAULT now()
);

CREATE INDEX idx_ai_logs_task_id ON ai_prioritization_logs (task_id);
CREATE INDEX idx_ai_logs_user_id ON ai_prioritization_logs (user_id, triggered_at DESC);

