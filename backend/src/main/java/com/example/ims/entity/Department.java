package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 회사별 부서/팀 조직 마스터 엔티티입니다.
 * [매핑 테이블명] `departments`
 * [주요 연관관계(FK)] 없음 (`department_roles`, `users`에서 참조)
 * [감사/동시성 정책] `(company_name, code)` 복합 유니크 제약, `is_active` 활성 상태 및 표시순서 관리
 */
@Entity
@Table(name = "departments", uniqueConstraints = {
    @UniqueConstraint(name = "uq_departments_company_code", columnNames = {"company_name", "code"})
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Department {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_name", nullable = false, length = 100)
    private String companyName;

    @Column(nullable = false, length = 50)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Builder.Default
    @Column(name = "display_order", nullable = false)
    private Integer displayOrder = 0;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
