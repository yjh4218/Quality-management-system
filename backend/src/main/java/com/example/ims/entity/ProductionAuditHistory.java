package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * [기능 정의] 신제품 생산감리 상태 변경 및 점검 이력 엔티티
 * [매핑 테이블명] production_audit_histories (기본 테이블명)
 * [주요 연관관계(FK)] ProductionAudit(production_audit_id)
 * [감사/동시성 정책] 감리 진행 단계별 변경 이력 불변 기록
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductionAuditHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long auditId;

    private String modifier;

    private Long modifierId;
    private String modifierUsername;
    private String modifierName;
    private String modifierCompany;

    private LocalDateTime modifiedAt;

    private String fieldName;

    @Column(columnDefinition = "TEXT")
    private String oldValue;

    @Column(columnDefinition = "TEXT")
    private String newValue;

    @PrePersist
    protected void onUpdate() {
        this.modifiedAt = LocalDateTime.now();
    }
}
