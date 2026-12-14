package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 포장사양서 BOM 상세 항목 엔티티
 * [매핑 테이블명] packaging_spec_bom_items
 * [주요 연관관계(FK)] PackagingSpecification(packaging_spec_id), PackagingMaterial(material_id)
 * [감사/동시성 정책] 마스터 포장재 참조 및 개별 규격/사용량 관리
 */
@Entity
@Table(name = "packaging_spec_bom_items")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PackagingSpecBomItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "packaging_spec_id")
    private PackagingSpecification packagingSpec;

    @ManyToOne(fetch = FetchType.LAZY, cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @JoinColumn(name = "master_material_id")
    private MasterPackagingMaterial masterMaterial;

    private String specification; // 규격 (개별 수정 가능)

    private Double usageCount; // 사용량

    private Integer sortOrder;
}
