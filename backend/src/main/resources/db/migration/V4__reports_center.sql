CREATE TABLE report_templates (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    description TEXT,
    report_type VARCHAR(40) NOT NULL,
    config_json TEXT NOT NULL,
    favorite BOOLEAN NOT NULL DEFAULT FALSE,
    last_generated_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_report_templates_user ON report_templates(user_id);

CREATE TABLE report_schedules (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    template_id UUID REFERENCES report_templates(id) ON DELETE CASCADE,
    title VARCHAR(140) NOT NULL,
    report_type VARCHAR(40) NOT NULL,
    frequency VARCHAR(20) NOT NULL,
    export_format VARCHAR(10) NOT NULL DEFAULT 'pdf',
    recipient_email VARCHAR(255),
    next_run_date DATE NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    last_sent_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_report_schedules_user_next ON report_schedules(user_id, next_run_date);

CREATE TABLE report_shares (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    report_type VARCHAR(40) NOT NULL,
    title VARCHAR(160) NOT NULL,
    snapshot_json TEXT NOT NULL,
    token VARCHAR(120) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_report_shares_token ON report_shares(token);
CREATE INDEX idx_report_shares_user ON report_shares(user_id);
