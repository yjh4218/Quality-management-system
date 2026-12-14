package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 전자결재 대상 업무 문서 유형 마스터 엔티티입니다.
 * [매핑 테이블명] `approval_doc_types`
 * [주요 연관관계(FK)] 없음 (`approval_documents`, `approval_templates`에서 참조)
 * [감사/동시성 정책] `code` 유니크 제약 및 `is_active` 활성 여부 관리
 */
@Entity
@Table(name = "approval_doc_types")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalDocType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 50)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "source_table", nullable = false, length = 100)
    private String sourceTable;

    @Column(name = "source_screen", length = 100)
    private String sourceScreen;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
