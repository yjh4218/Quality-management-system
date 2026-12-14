package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * [기능 정의] 사용자/역할별 대시보드 위젯 배치 레이아웃 엔티티입니다.
 * [매핑 테이블명] `dashboard_layouts`
 * [주요 연관관계(FK)] 없음 (`widgetConfig` JSON으로 위젯 ID 배열 저장)
 * [감사/동시성 정책] `name` 유니크 제약 및 `@PrePersist`/`@PreUpdate` 타임스탬프 자동 갱신
 */
@Entity
@Table(name = "dashboard_layouts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DashboardLayout {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String widgetConfig; // JSON array of widget IDs

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
