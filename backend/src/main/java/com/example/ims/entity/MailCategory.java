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
 * [기능 정의] 동적 메일 발송 카테고리 및 치환 변수 메타데이터 엔티티입니다.
 * [매핑 테이블명] `mail_categories`
 * [주요 연관관계(FK)] 없음
 * [감사/동시성 정책] `categoryCode` 유니크 제약 및 `deleted` 논리 삭제 관리
 */
@Entity
@Table(name = "mail_categories")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MailCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    @jakarta.validation.constraints.NotBlank(message = "카테고리 코드는 필수입니다.")
    private String categoryCode; // e.g. CLAIM, PRODUCTION_AUDIT

    @Column(nullable = false)
    @jakarta.validation.constraints.NotBlank(message = "카테고리 이름은 필수입니다.")
    private String categoryName; // e.g. 클레임 관리, 생산감리

    @Column(columnDefinition = "TEXT")
    private String availableVariables; // Format: claimNumber:클레임 문서번호, productName:제품명

    @Builder.Default
    @Column(nullable = false)
    private Boolean deleted = false;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
