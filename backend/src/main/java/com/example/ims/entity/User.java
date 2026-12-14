package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import java.time.LocalDateTime;

/**
 * [기능 정의] 시스템 사용자 계정·역할·소속 제조사·보안 상태 엔티티
 * [매핑 테이블명] users
 * [주요 연관관계(FK)] Manufacturer(manufacturer_id)
 * [감사/동시성 정책] 로그인 실패 잠금(locked), 관리자 승인(enabled), 이메일 인증 및 @CreationTimestamp 관리
 */
@Entity
@Table(name = "users", indexes = {
    @Index(name = "idx_verification_token", columnList = "verification_token")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreationTimestamp
    private LocalDateTime createdAt;

    @Column(unique = true, nullable = false)
    private String username;

    @Column(nullable = false)
    private String password;

    private String name;

    @Column(name = "company_name")
    private String companyName;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "manufacturer_id")
    private Manufacturer manufacturer;

    private String department;

    private String position;

    private String email;

    private String phone;

    // e.g. ROLE_USER, ROLE_ADMIN
    private String role;

    // Admin approval required
    @Column(nullable = false)
    private Boolean enabled;

    @Builder.Default
    private Integer failedAttempts = 0;

    @Builder.Default
    private Boolean locked = false;

    @Builder.Default
    private Boolean passwordResetRequired = false;

    private LocalDateTime lastLogin;

    @Builder.Default
    @Column(name = "email_verified")
    private Boolean emailVerified = false;

    @Column(name = "verification_token")
    private String verificationToken;

    // --- Compatibility Getters for Boolean wrappers ---
    /**
     * 계정 활성화(관리자 승인 완료) 여부를 반환합니다.
     * @return 활성화 여부 (null-safe)
     */
    public boolean isEnabled() {
        return Boolean.TRUE.equals(enabled);
    }

    /**
     * 로그인 실패 누적 등으로 인한 계정 잠금 여부를 반환합니다.
     * @return 잠금 여부 (null-safe)
     */
    public boolean isLocked() {
        return Boolean.TRUE.equals(locked);
    }

    /**
     * 이메일 소유권 인증 완료 여부를 반환합니다.
     * @return 인증 완료 여부 (null-safe)
     */
    public boolean isEmailVerified() {
        return Boolean.TRUE.equals(emailVerified);
    }
}
