package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 전자결재 및 업무 이벤트별 알림 발송 채널(IN_APP/EMAIL 등) 규칙 엔티티입니다.
 * [매핑 테이블명] `notification_rules`
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] `is_active` 활성 여부 관리
 */
@Entity
@Table(name = "notification_rules")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_type", nullable = false, length = 30)
    private String eventType;

    @Column(nullable = false, length = 20)
    private String channel;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;
}
