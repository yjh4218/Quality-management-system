package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 제품 구성품(부자재/구성요소) 엔티티
 * [매핑 테이블명] product_components
 * [주요 연관관계(FK)] Product(product_id)
 * [감사/동시성 정책] 부모 제품 엔티티와 함께 관리
 */
@Entity
@Table(name = "product_components")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductComponent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String itemCode;
    private String productName;
    private Integer quantity;
    private String capacity; // 용구 정보용 추가
    private String weight; // 중량 정보용 추가
}
