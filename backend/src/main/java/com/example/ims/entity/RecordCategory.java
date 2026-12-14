package com.example.ims.entity;

/**
 * [기능 정의] 품질기록물 분류(DHR/DMR/QMS 기록) 열거형
 * [매핑 테이블명] Enum (문서/기록 관리 분류 컬럼 매핑)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 불변 코드성 Enum
 */
public enum RecordCategory {
    /** 제품표준서 및 기준규격서 */
    SPECIFICATION("제품표준서 및 기준규격서 (Specification)"),
    /** 제조지시 및 제조기록서 */
    BATCH_RECORD("제조지시 및 제조기록서 (Batch Production Record)"),
    /** 원자재 및 완제품 시험성적서 */
    TEST_REPORT("원자재 및 완제품 시험성적서 (Test Certificate/COA)"),
    /** 출하승인 및 적합판정서 */
    RELEASE_RECORD("출하승인 및 적합판정서 (Market Release Record)"),
    /** 변경관리 및 영향평가서 */
    CHANGE_RECORD("변경관리 및 영향평가서 (Change Control Record)"),
    /** 시정 및 예방조치 보고서 */
    CAPA_RECORD("시정 및 예방조치 보고서 (CAPA Record)"),
    /** 부적합품 보고서 */
    NCR_RECORD("부적합품 보고서 (NCR Record)"),
    /** 내부심사 및 경영검토 기록서 */
    AUDIT_RECORD("내부심사 및 경영검토 기록서 (Internal Audit & MR)"),
    /** 설비적격성 및 검교정 성적서 */
    FACILITY_RECORD("설비적격성 및 검교정 성적서 (Equipment & Calibration)"),
    /** 고객불만 및 이상사례 보고서 */
    COMPLAINT_RECORD("고객불만 및 이상사례 보고서 (Complaint & Vigilance)"),
    /** 교육훈련 및 자격인정서 */
    TRAINING_RECORD("교육훈련 및 자격인정서 (Training & Qualification)");

    private final String description;

    RecordCategory(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
