package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 노코드 동적 화면 빌더로 생성·관리되는 화면 정의 마스터 엔티티입니다.
 * [매핑 테이블명] `dynamic_screen`
 * [주요 연관관계(FK)] 없음 (`dynamic_menu`, `screen_grid_column`, `screen_search_field` 등에서 참조)
 * [감사/동시성 정책] `screen_code` 유니크 제약, `is_active` 활성 여부 및 행 선택 옵션 관리
 */
@Entity
@Table(name = "dynamic_screen", indexes = {
    @Index(name = "idx_dynamic_screen_code", columnList = "screen_code", unique = true)
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicScreen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "screen_code", unique = true, nullable = false, length = 50)
    private String screenCode;

    @Column(name = "screen_name", nullable = false, length = 100)
    private String screenName;

    @Builder.Default
    @Column(name = "screen_type", length = 20)
    private String screenType = "GRID";

    @Column(name = "api_endpoint", length = 200)
    private String apiEndpoint;

    @Column(name = "target_table", length = 100)
    private String targetTable;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Builder.Default
    @Column(name = "enable_row_selection")
    private Boolean enableRowSelection = false;

    @Builder.Default
    @Column(name = "row_selection_mode", length = 10)
    private String rowSelectionMode = "MULTI";

    @Builder.Default
    @Column(name = "is_active")
    private Boolean isActive = true;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
