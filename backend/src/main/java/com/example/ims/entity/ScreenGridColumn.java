package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 동적 화면 AG-Grid 컬럼 및 대시보드 차원/측정값 메타데이터 엔티티
 * [매핑 테이블명] screen_grid_column
 * [주요 연관관계(FK)] DynamicScreen(screen_id), MasterDataSource(relation_source_id)
 * [감사/동시성 정책] 동적 화면 빌더 메타데이터로 사용자 뷰 설정과 연계
 */
@Entity
@Table(name = "screen_grid_column", indexes = {
    @Index(name = "idx_screen_grid_column_screen", columnList = "screen_id")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScreenGridColumn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "screen_id", nullable = false)
    private DynamicScreen screen;

    @Column(name = "field_key", nullable = false, length = 50)
    private String fieldKey;

    @Column(nullable = false, length = 50)
    private String label;

    @Column(name = "field_type", nullable = false, length = 20)
    private String fieldType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "relation_source_id")
    private MasterDataSource relationSource;

    private Integer width;

    @Builder.Default
    private Boolean sortable = true;

    @Builder.Default
    private Boolean editable = false;

    @Builder.Default
    @Column(name = "display_order")
    private Integer displayOrder = 0;

    @Builder.Default
    @Column(name = "is_measure")
    private Boolean isMeasure = false;

    @Builder.Default
    @Column(name = "is_dimension")
    private Boolean isDimension = false;

    @Column(name = "aggregation_type", length = 10)
    private String aggregationType;

    @Builder.Default
    @Column(name = "is_primary_date")
    private Boolean isPrimaryDate = false;

    @Builder.Default
    @Column(name = "is_excluded_from_dashboard")
    private Boolean isExcludedFromDashboard = false;
}
