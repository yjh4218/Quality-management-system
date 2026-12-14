package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 전자결재 문서별 사용자 열람(읽음) 이력 엔티티입니다.
 * [매핑 테이블명] `approval_document_reads`
 * [주요 연관관계(FK)] `document_id`, `user_id` (복합 유니크 제약 `uk_approval_doc_user_read`)
 * [감사/동시성 정책] 불변 열람 기록 (`read_at` 자동 생성)
 */
@Entity
@Table(
    name = "approval_document_reads",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_approval_doc_user_read", columnNames = {"document_id", "user_id"})
    },
    indexes = {
        @Index(name = "idx_approval_doc_reads_user", columnList = "user_id"),
        @Index(name = "idx_approval_doc_reads_doc", columnList = "document_id")
    }
)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalDocumentRead {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "document_id", nullable = false)
    private Long documentId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @CreationTimestamp
    @Column(name = "read_at", nullable = false, updatable = false)
    private LocalDateTime readAt;
}
