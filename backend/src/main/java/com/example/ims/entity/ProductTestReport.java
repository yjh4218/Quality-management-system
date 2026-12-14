package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 품목별 시험성적서(국문/영문 COA 등) 첨부 및 판정 이력 엔티티
 * [매핑 테이블명] product_test_reports
 * [주요 연관관계(FK)] Product(product_id), StoredFile
 * [감사/동시성 정책] 시험성적서 업로드 및 버전/이력 관리
 */
@Entity
@Table(name = "product_test_reports")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@org.hibernate.annotations.SQLRestriction("is_deleted = false")
public class ProductTestReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Product product;

    private String reportName;
    
    @Column(nullable = false)
    private String fileName;
    
    @Column(nullable = false)
    private String filePath;
    
    private String fileType;

    @CreationTimestamp
    private LocalDateTime uploadedAt;

    @Builder.Default
    @Column(name = "is_deleted", columnDefinition = "boolean default false")
    private Boolean isDeleted = false;

    private LocalDateTime deletedAt;
}
