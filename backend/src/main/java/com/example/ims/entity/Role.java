package com.example.ims.entity;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 사용자 역할(RBAC) 및 동적 메뉴·액션 권한 설정 엔티티
 * [매핑 테이블명] roles
 * [주요 연관관계(FK)] User(role_id), DashboardLayout(dashboard_layout_id)
 * [감사/동시성 정책] 시스템 기본 역할 보호(isSystemRole) 및 @CreationTimestamp/@UpdateTimestamp 감사
 */
@Entity
@Table(name = "roles")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "role_key", unique = true, nullable = false)
    @jakarta.validation.constraints.NotBlank(message = "역할 키는 필수입니다.")
    private String roleKey;

    @Column(name = "display_name", nullable = false)
    @jakarta.validation.constraints.NotBlank(message = "역할 표시명은 필수입니다.")
    private String displayName;

    @Column(columnDefinition = "TEXT")
    private String description;

    @JsonProperty("isSystemRole")
    @Column(name = "is_system_role")
    @Builder.Default
    private boolean isSystemRole = false;

    @Column(name = "allowed_menus", columnDefinition = "TEXT")
    private String allowedMenus;

    @Column(name = "allowed_permissions", columnDefinition = "TEXT")
    private String allowedPermissions;

    @Column(name = "dashboard_layout_id")
    private Long dashboardLayoutId;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
