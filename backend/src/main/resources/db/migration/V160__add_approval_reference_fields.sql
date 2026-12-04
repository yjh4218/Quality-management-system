-- V160: Add reference_type and reference_id to approval_documents for cross-module deep-linking
ALTER TABLE approval_documents ADD COLUMN IF NOT EXISTS reference_type VARCHAR(60);
ALTER TABLE approval_documents ADD COLUMN IF NOT EXISTS reference_id BIGINT;

CREATE INDEX IF NOT EXISTS idx_approval_docs_ref_type_id
    ON approval_documents (reference_type, reference_id);

UPDATE approval_documents d
SET reference_type = (SELECT dt.code FROM approval_doc_types dt WHERE dt.id = d.doc_type_id),
    reference_id = d.source_record_id
WHERE d.source_record_id IS NOT NULL
  AND (d.reference_type IS NULL OR d.reference_id IS NULL);
