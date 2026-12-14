package com.example.ims.entity;

import jakarta.persistence.*;

/**
 * [기능 정의] 관리자가 추가 정의하는 협력사 필수서류 커스텀 유형 엔티티입니다.
 * [매핑 테이블명] `custom_document_types`
 * [주요 연관관계(FK)] 없음 (`document_requirements.custom_document_type_id`에서 참조)
 * [감사/동시성 정책] `is_active` 활성 여부, 갱신 주기(`period_months`) 및 적용 범위(`DocumentScope`) 관리
 */
@Entity
@Table(name = "custom_document_types")
public class CustomDocumentType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(name = "period_months", nullable = false)
    private Integer periodMonths;

    @Column(name = "recurrence_type", nullable = false)
    private String recurrenceType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocumentScope scope;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    public CustomDocumentType() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Integer getPeriodMonths() { return periodMonths; }
    public void setPeriodMonths(Integer periodMonths) { this.periodMonths = periodMonths; }
    public String getRecurrenceType() { return recurrenceType; }
    public void setRecurrenceType(String recurrenceType) { this.recurrenceType = recurrenceType; }
    public DocumentScope getScope() { return scope; }
    public void setScope(DocumentScope scope) { this.scope = scope; }
    public Boolean getIsActive() { return isActive; }
    public boolean isActive() { return isActive != null && isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }

    // Builder
    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private String name;
        private Integer periodMonths;
        private String recurrenceType;
        private DocumentScope scope;
        private Boolean isActive = true;

        public Builder name(String v) { this.name = v; return this; }
        public Builder periodMonths(Integer v) { this.periodMonths = v; return this; }
        public Builder recurrenceType(String v) { this.recurrenceType = v; return this; }
        public Builder scope(DocumentScope v) { this.scope = v; return this; }
        public Builder isActive(Boolean v) { this.isActive = v; return this; }

        public CustomDocumentType build() {
            CustomDocumentType e = new CustomDocumentType();
            e.name = this.name;
            e.periodMonths = this.periodMonths;
            e.recurrenceType = this.recurrenceType;
            e.scope = this.scope;
            e.isActive = this.isActive;
            return e;
        }
    }

    @Override
    public String toString() {
        return "CustomDocumentType{id=" + id + ", name='" + name + "', scope=" + scope + "}";
    }
}
