package com.example.ims.entity;

/**
 * [기능 정의] 기본 제공 협력사 필수서류 4종(MSDS, 제조공정도, 제품표준서, 안정성시험자료) 열거형입니다.
 * [매핑 테이블명] Enum (`document_requirements.document_enum_type`)
 * [주요 연관관계(FK)] `DocumentScope`, `RecurrenceType`
 * [감사/동시성 정책] 서류별 적용 범위·갱신 주기(개월) 메타데이터 정의
 */
public enum DocumentEnumType {
    MSDS(DocumentScope.PRODUCT, RecurrenceType.PERIODIC, 12),
    MANUFACTURING_PROCESS_CHART(DocumentScope.PRODUCT, RecurrenceType.ONE_TIME, 0),
    PRODUCT_STANDARD(DocumentScope.PRODUCT, RecurrenceType.ONE_TIME, 0),
    STABILITY_TEST(DocumentScope.PRODUCT, RecurrenceType.ONE_TIME, 0);

    private final DocumentScope scope;
    private final RecurrenceType recurrenceType;
    private final int periodMonths;

    DocumentEnumType(DocumentScope scope, RecurrenceType recurrenceType, int periodMonths) {
        this.scope = scope;
        this.recurrenceType = recurrenceType;
        this.periodMonths = periodMonths;
    }

    public DocumentScope getScope() {
        return scope;
    }

    public RecurrenceType getRecurrenceType() {
        return recurrenceType;
    }

    public int getPeriodMonths() {
        return periodMonths;
    }

    public String getDescription() {
        switch (this) {
            case MSDS: return "MSDS (물질안전보건자료)";
            case MANUFACTURING_PROCESS_CHART: return "제조공정리스트 / 제조공정도";
            case PRODUCT_STANDARD: return "제품표준서 / 벌크규격서";
            case STABILITY_TEST: return "안정성시험자료";
            default: return this.name();
        }
    }
}
