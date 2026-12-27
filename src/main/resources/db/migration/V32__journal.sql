CREATE TABLE t_journal_entry (
    id          uuid PRIMARY KEY,
    facility_id uuid        NOT NULL REFERENCES m_facility (id),
    entry_date  date        NOT NULL,
    source      varchar(20) NOT NULL,
    reference   uuid,
    description varchar(500),
    posted_by   uuid        NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz
);
CREATE INDEX idx_journal_entry_date ON t_journal_entry (facility_id, entry_date);

CREATE TABLE t_journal_line (
    id          uuid PRIMARY KEY,
    facility_id uuid        NOT NULL REFERENCES m_facility (id),
    entry_id    uuid        NOT NULL REFERENCES t_journal_entry (id),
    account     varchar(20) NOT NULL,
    debit       bigint      NOT NULL,
    credit      bigint      NOT NULL,
    created_at  timestamptz,
    updated_at  timestamptz,
    CONSTRAINT ck_journal_line_side CHECK (debit >= 0 AND credit >= 0 AND (debit = 0) <> (credit = 0))
);
CREATE INDEX idx_journal_line_entry ON t_journal_line (entry_id);

CREATE TRIGGER t_journal_entry_append_only
    BEFORE UPDATE OR DELETE ON t_journal_entry
    FOR EACH ROW EXECUTE FUNCTION reject_change();
CREATE TRIGGER t_journal_line_append_only
    BEFORE UPDATE OR DELETE ON t_journal_line
    FOR EACH ROW EXECUTE FUNCTION reject_change();
