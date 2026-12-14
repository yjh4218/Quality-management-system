package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import jakarta.persistence.EntityListeners;

import java.time.LocalDateTime;

/**
 * [기능 정의] QMS 실시간 알림(SSE/인앱 알림함) JPA 엔티티입니다.
 * [매핑 테이블명] `notifications`
 * [주요 연관관계(FK)] 없음 (`targetUsername`, `targetRole`, `targetCompanyName` 기반 수신 대상 매핑)
 * [감사/동시성 정책] `@SQLRestriction` 기반 `is_deleted` 소프트 삭제, 일련번호 체계(`NTF-YYYYMMDD-000`), 읽음 상태 관리
 */
@Entity
@Table(name = "notifications")
@org.hibernate.annotations.SQLRestriction("(is_deleted = false OR is_deleted IS NULL)")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EntityListeners(org.springframework.data.jpa.domain.support.AuditingEntityListener.class)
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notification_number", unique = true, nullable = false)
    private String notificationNumber;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String message;

    @Column(nullable = false)
    private String type; // 'CLAIM', 'PRODUCTION_AUDIT', 'USER_APPROVAL', 'ANNOUNCEMENT'

    @Column(name = "target_username")
    private String targetUsername;

    @Column(name = "target_role")
    private String targetRole;

    @Column(name = "target_company_name")
    private String targetCompanyName;

    @Builder.Default
    @Column(name = "is_read", nullable = false)
    private boolean isRead = false;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    @Column(name = "link_url")
    private String linkUrl;

    @Builder.Default
    @Column(name = "is_deleted", nullable = false)
    private boolean isDeleted = false;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
