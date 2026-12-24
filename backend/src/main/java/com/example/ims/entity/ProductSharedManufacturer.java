package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * [기능 정의] 품질 담당자가 지정한 기획세트의 공동 제조사
 * [매핑 테이블명] product_shared_manufacturers
 */
@Entity
@Table(name = "product_shared_manufacturers",
        uniqueConstraints = @UniqueConstraint(columnNames = { "product_id", "manufacturer_id" }),
        indexes = @Index(name = "idx_product_shared_manufacturers_mfr", columnList = "manufacturer_id"))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductSharedManufacturer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "manufacturer_id", nullable = false)
    private Long manufacturerId;

    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
