package com.example.ims.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 다층 구조(Multi-Layer) 포장재의 개별 재질 레이어 엔티티입니다.
 * [매핑 테이블명] `master_packaging_material_layers`
 * [주요 연관관계(FK)] `master_material_id` -> `master_packaging_materials.id` (`@ManyToOne`)
 * [감사/동시성 정책] 레이어 순번(`layerSeq`), 재질명, 중량(g), 두께(um) 보관
 */
@Entity
@Table(name = "master_packaging_material_layers")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MasterPackagingMaterialLayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer layerSeq; // 레이어 순차 (1, 2, 3...)

    @Column(nullable = false)
    private String materialName; // 재질명

    @Column(nullable = false)
    private Double weight; // 중량 (g)

    @Column(nullable = false)
    private Double thickness; // 두께 (um)

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "master_material_id")
    @JsonBackReference
    private MasterPackagingMaterial masterMaterial;
}
