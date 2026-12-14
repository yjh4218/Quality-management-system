package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 동적 화면 서브페이지(등록/수정 모달) 입력 폼 필드 메타데이터 엔티티
 * [매핑 테이블명] screen_form_field
 * [주요 연관관계(FK)] ScreenSubPage(sub_page_id), MasterDataSource(relation_source_id)
 * [감사/동시성 정책] 동적 화면 빌더 메타데이터로 관리자 설정 변경 시 갱신
 */
@Entity
@Table(name = "screen_form_field")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScreenFormField {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sub_page_id", nullable = false)
    private ScreenSubPage subPage;

    @Column(name = "field_key", nullable = false, length = 50)
    private String fieldKey;

    @Column(nullable = false, length = 50)
    private String label;

    @Column(name = "field_type", nullable = false, length = 20)
    private String fieldType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "relation_source_id")
    private MasterDataSource relationSource;

    @Builder.Default
    @Column(name = "is_required")
    private Boolean isRequired = false;

    @Builder.Default
    @Column(name = "display_order")
    private Integer displayOrder = 0;

    @Builder.Default
    @Column(name = "max_file_count")
    private Integer maxFileCount = 5;

    @Column(name = "accepted_file_types", length = 100)
    private String acceptedFileTypes;
}
