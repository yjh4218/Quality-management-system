-- V154: QMS 전역 고속 조회를 위한 핵심 업무 복합 B-Tree 인덱스 추가 (H2 & PostgreSQL 상호 호환)
-- 클레임, NCR, CAPA, 변경관리, 결재, 알림, 감사로그, 메일발송 등 핵심 업무 및 대시보드 쿼리 가속

-- 1. 클레임 (Claims)
CREATE INDEX IF NOT EXISTS idx_claims_receipt_mfr ON claims (receipt_date DESC, manufacturer);
CREATE INDEX IF NOT EXISTS idx_claims_quality_status ON claims (quality_status, receipt_date DESC);
CREATE INDEX IF NOT EXISTS idx_claims_item_code ON claims (item_code);

-- 2. 부적합 보고서 (NCR Reports)
CREATE INDEX IF NOT EXISTS idx_ncr_status_created ON ncr_reports (status, created_at DESC);

-- 3. 시정 및 예방조치 (CAPA Records)
CREATE INDEX IF NOT EXISTS idx_capa_status_target_completion ON capa_records (status, target_completion_date DESC);

-- 4. 변경점 관리 (Change Requests)
CREATE INDEX IF NOT EXISTS idx_cr_status_created ON change_requests (status, created_at DESC);

-- 5. 안전성 평가 (Complaint Safety Evaluations)
CREATE INDEX IF NOT EXISTS idx_cse_status_date ON complaint_safety_evaluations (evaluation_status, evaluation_date DESC);

-- 6. 전자결재 문서 (Approval Documents)
CREATE INDEX IF NOT EXISTS idx_approval_status_created ON approval_documents (status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_approval_submitted_status ON approval_documents (submitted_by, status);

-- 7. 실시간 알림 (Notifications)
CREATE INDEX IF NOT EXISTS idx_notifications_user_read ON notifications (target_username, is_read, created_at DESC);

-- 8. 감사추적 로그 (Audit Logs)
CREATE INDEX IF NOT EXISTS idx_audit_modified_action ON audit_logs (modified_at DESC);
CREATE INDEX IF NOT EXISTS idx_audit_entity ON audit_logs (entity_type, entity_id);

-- 9. 메일 발송 및 외부 연계 이력 (Mail & External Integration)
CREATE INDEX IF NOT EXISTS idx_mail_sent_status ON mail_dispatch_histories (sent_at DESC, status);
CREATE INDEX IF NOT EXISTS idx_ext_integration_created ON external_integration_logs (created_at DESC);
