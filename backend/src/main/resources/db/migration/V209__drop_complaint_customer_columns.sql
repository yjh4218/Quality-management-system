-- 안전성 평가에서 고객 이름·연락처를 받지 않는다. 저장돼 있던 값도 함께 지워진다.
ALTER TABLE complaint_safety_evaluations DROP COLUMN IF EXISTS customer_name;
ALTER TABLE complaint_safety_evaluations DROP COLUMN IF EXISTS customer_contact;
