package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 이벤트 유형별 알림 수신 대상 역할 매핑 설정 엔티티입니다.
 * [매핑 테이블명] `notification_settings`
 * [주요 연관관계(FK)] 없음 (`targetRoles` 문자열에 수신 역할 목록 저장)
 * [감사/동시성 정책] `eventType` 유니크 제약
 */
@Entity
@Table(name = "notification_settings")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_type", unique = true, nullable = false)
    private String eventType;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "source_domain")
    private String sourceDomain;

    @Column(name = "source_action")
    private String sourceAction;

    @Column(name = "target_roles", length = 500)
    private String targetRoles;
}
