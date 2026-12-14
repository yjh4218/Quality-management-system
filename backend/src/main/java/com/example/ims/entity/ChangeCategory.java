package com.example.ims.entity;

/**
 * [기능 정의] 변경관리 대상 분류(ISO 13485:2016 §7.3.9 / ISO 22716:2007 §11) 열거형입니다.
 * [매핑 테이블명] Enum (`change_requests.category`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 제품·공정·문서·공급업체·설비·소프트웨어 변경 분류
 */
public enum ChangeCategory {
    /** 제품/사양/원자재 */
    PRODUCT("제품/사양/원자재"),
    /** 제조/포장/시험 공정 */
    PROCESS("제조/포장/시험 공정"),
    /** 통제문서/SOP/DMR */
    DOCUMENT("통제문서/SOP/DMR"),
    /** 공급업체/외주제조 */
    SUPPLIER("공급업체/외주제조"),
    /** 시설/유틸리티/제조설비 */
    FACILITY_EQUIPMENT("시설/유틸리티/제조설비"),
    /** 소프트웨어/전산시스템 */
    SOFTWARE_SYSTEM("소프트웨어/전산시스템");

    private final String description;

    ChangeCategory(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
