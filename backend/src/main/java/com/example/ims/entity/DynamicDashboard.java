package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 노코드 동적 화면을 기반으로 생성되는 규칙 기반 대시보드 마스터 엔티티입니다.
 * [매핑 테이블명] `dynamic_dashboard`
 * [주요 연관관계(FK)] `source_screen_id` -> `dynamic_screen.id` (`@ManyToOne`)
 * [감사/동시성 정책] 생성자(`created_by`) 및 생성일시(`created_at`) 기록
 */
@Entity
@Table(name = "dynamic_dashboard")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicDashboard {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_screen_id")
    private DynamicScreen sourceScreen;

    @Column(name = "dashboard_name", nullable = false, length = 100)
    private String dashboardName;

    @Column(name = "created_by")
    private Long createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
