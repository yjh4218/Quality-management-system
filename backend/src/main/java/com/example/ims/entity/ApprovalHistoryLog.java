package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 전자결재 문서 처리 감사 이력 엔티티입니다.
 * [매핑 테이블명] `approval_history_logs`
 * [주요 연관관계(FK)] `document_id` -> `approval_documents.id`, `actor_user_id` -> `users.id`
 * [감사/동시성 정책] 불변 처리 로그 (`detail_json`에 상세 변경/의견 기록)
 */
@Entity
@Table(name = "approval_history_logs", indexes = {
    @Index(name = "idx_approval_history_doc", columnList = "document_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalHistoryLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "document_id", nullable = false)
    @ToString.Exclude
    private ApprovalDocument document;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id", nullable = false)
    private User actorUser;

    @Column(nullable = false, length = 30)
    private String action;

    @Column(name = "detail_json", columnDefinition = "TEXT")
    private String detailJson;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
