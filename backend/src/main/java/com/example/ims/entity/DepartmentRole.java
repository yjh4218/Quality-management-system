package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 부서별 역할(부서장·담당자 등) 사용자 매핑 엔티티입니다.
 * [매핑 테이블명] `department_roles`
 * [주요 연관관계(FK)] `department_id` -> `departments.id`, `user_id` -> `users.id`
 * [감사/동시성 정책] `is_active` 활성 여부 및 재직 기간(`started_at` ~ `ended_at`) 이력 관리
 */
@Entity
@Table(name = "department_roles", indexes = {
    @Index(name = "idx_dept_roles_active", columnList = "department_id, role_code, is_active")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DepartmentRole {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @Column(name = "role_code", nullable = false, length = 30)
    private String roleCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Builder.Default
    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    @Builder.Default
    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt = LocalDateTime.now();

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
