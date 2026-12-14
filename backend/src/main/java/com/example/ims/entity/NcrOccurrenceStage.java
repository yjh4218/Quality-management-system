package com.example.ims.entity;

/**
 * [기능 정의] 부적합 발생 단계/영역(ISO 13485:2016 §8.3 / ISO 22716:2007 §8.4) 열거형입니다.
 * [매핑 테이블명] Enum (`non_conformance_reports.stage`)
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] 입고검사·제조공정·완제품출하·보관안정성·시판후불만·공급업체평가 구분
 */
public enum NcrOccurrenceStage {
    /** 입고 검사 (원자재/부자재) */
    INCOMING_INSPECTION("입고 검사 (원자재/부자재)"),
    /** 제조공정 (조제/충진/포장) */
    IN_PROCESS("제조공정 (조제/충진/포장)"),
    /** 완제품 검사 및 출하 승인 */
    FINAL_RELEASE("완제품 검사 및 출하 승인"),
    /** 보관창고 및 안정성 시험 */
    STORAGE_STABILITY("보관창고 및 안정성 시험"),
    /** 시판 후 불만 및 반품 */
    MARKET_COMPLAINT("시판 후 불만 및 반품"),
    /** 공급업체 평가 및 정기실사 */
    SUPPLIER_AUDIT("공급업체 평가 및 정기실사"),
    /** 기타 */
    OTHER("기타");

    private final String description;

    NcrOccurrenceStage(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }
}
