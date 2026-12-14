package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 대시보드 빌더 위젯 유형 카탈로그 엔티티
 * [매핑 테이블명] widget_catalog
 * [주요 연관관계(FK)] DashboardWidget 참조 메타데이터
 * [감사/동시성 정책] 정적 위젯 카탈로그
 */
@Entity
@Table(name = "widget_catalog")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WidgetCatalog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "widget_type", nullable = false, length = 30)
    private String widgetType;

    @Column(name = "compatible_data_type", length = 20)
    private String compatibleDataType;

    @Column(name = "component_key", nullable = false, length = 50)
    private String componentKey;

    @Column(name = "design_token", length = 50)
    private String designToken;
}
