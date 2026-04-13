-- V3: Create tasks table
CREATE TYPE task_status   AS ENUM ('TODO', 'IN_PROGRESS', 'DONE', 'ARCHIVED');
CREATE TYPE task_priority AS ENUM ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL');

CREATE TABLE tasks (
    id                UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           UUID            NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category_id       UUID            REFERENCES task_categories(id) ON DELETE SET NULL,
    title             VARCHAR(255)    NOT NULL,
    description       TEXT,
    status            task_status     NOT NULL DEFAULT 'TODO',
    priority          task_priority   NOT NULL DEFAULT 'MEDIUM',
    ai_priority_score DOUBLE PRECISION,
    due_date          DATE,
    created_at        TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ     NOT NULL DEFAULT now()
);

CREATE INDEX idx_tasks_user_status   ON tasks (user_id, status);
CREATE INDEX idx_tasks_user_due_date ON tasks (user_id, due_date);
CREATE INDEX idx_tasks_user_ai_score ON tasks (user_id, ai_priority_score DESC NULLS LAST);
CREATE INDEX idx_tasks_category_id   ON tasks (category_id);

