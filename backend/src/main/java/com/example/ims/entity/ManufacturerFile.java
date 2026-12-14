package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 제조사 등록 서류(사업자등록증/영업등록증/보험증권 등) 첨부파일 엔티티입니다.
 * [매핑 테이블명] `manufacturer_files`
 * [주요 연관관계(FK)] `manufacturer_id` -> `manufacturers.id` (`@ManyToOne`)
 * [감사/동시성 정책] 서류 분류(`BIZ_REG`/`BIZ_LICENSE`/`INSURANCE`/`FACTORY_REG`/`OTHER`) 관리
 */
@Entity
@Table(name = "manufacturer_files")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ManufacturerFile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String filePath;
    private String fileName;

    // Category: BIZ_REG, BIZ_LICENSE, INSURANCE, FACTORY_REG, OTHER
    private String category;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manufacturer_id")
    @com.fasterxml.jackson.annotation.JsonBackReference("manufacturer-files")
    private Manufacturer manufacturer;
}
