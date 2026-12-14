package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import java.time.LocalDateTime;

/**
 * [기능 정의] 제조사 감리 평가 필드별 변경 감사 이력 엔티티입니다.
 * [매핑 테이블명] `manufacturer_audit_history`
 * [주요 연관관계(FK)] `auditId` (`manufacturer_audits.id` 논리 참조)
 * [감사/동시성 정책] 변경 전(`oldValue`)·후(`newValue`) 및 수정자 정보 불변 기록
 */
@Entity
@Table(name = "manufacturer_audit_history")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ManufacturerAuditHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long auditId;

    @Column(nullable = false)
    private String modifier; // Login ID or Name (Company)

    private Long modifierId;
    private String modifierUsername;
    private String modifierName;
    private String modifierCompany;

    @CreationTimestamp
    private LocalDateTime modifiedAt;

    private String fieldName;

    @Column(columnDefinition = "TEXT")
    private String oldValue;

    @Column(columnDefinition = "TEXT")
    private String newValue;
}
