package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 21 CFR Part 11 준수 전자서명 기록 및 무결성 해시 엔티티입니다.
 * [매핑 테이블명] `electronic_signatures`
 * [주요 연관관계(FK)] 없음 (`document_type` + `target_id` 논리 참조)
 * [감사/동시성 정책] `@SQLDelete`/`@SQLRestriction` 기반 소프트 삭제, SHA-256 서명 해시(`signature_hash`) 및 철회(`is_revoked`) 이력 보존
 */
@Entity
@Table(name = "electronic_signatures")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@SQLDelete(sql = "UPDATE electronic_signatures SET is_deleted = true, updated_at = NOW() WHERE id = ?")
@SQLRestriction("is_deleted = false")
public class ElectronicSignature {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "signature_number", unique = true, nullable = false, length = 50)
    private String signatureNumber;

    @Column(name = "document_type", nullable = false, length = 50)
    private String documentType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "target_number", length = 100)
    private String targetNumber;

    @Column(name = "target_title", length = 300)
    private String targetTitle;

    @Column(name = "signer_username", nullable = false, length = 100)
    private String signerUsername;

    @Column(name = "signer_full_name", nullable = false, length = 100)
    private String signerFullName;

    @Column(name = "signer_department", length = 100)
    private String signerDepartment;

    @Column(name = "signer_role", length = 100)
    private String signerRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "signature_meaning", nullable = false, length = 50)
    private SignatureMeaning signatureMeaning;

    @Column(name = "signature_reason", length = 500)
    private String signatureReason;

    @Column(name = "signed_at", nullable = false)
    private LocalDateTime signedAt;

    @Column(name = "ip_address", length = 100)
    private String ipAddress;

    @Column(name = "user_agent", length = 500)
    private String userAgent;

    @Enumerated(EnumType.STRING)
    @Column(name = "reauth_method", nullable = false, length = 50)
    private SignatureReauthMethod reauthMethod;

    @Column(name = "signature_hash", nullable = false, length = 64)
    private String signatureHash;

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    /** 해시 방식. null 이면 서버 문서 내용에 결속되지 않은 이전 방식 서명 */
    @Column(name = "content_hash_scheme", length = 20)
    private String contentHashScheme;

    @Column(name = "manifest_json", columnDefinition = "TEXT")
    private String manifestJson;

    @Column(name = "is_revoked", nullable = false)
    @Builder.Default
    private Boolean isRevoked = false;

    @Column(name = "requires_resign", nullable = false)
    @Builder.Default
    private Boolean requiresResign = false;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    @Column(name = "revoked_by", length = 100)
    private String revokedBy;

    @Column(name = "revocation_reason", length = 500)
    private String revocationReason;

    @Column(name = "is_deleted", nullable = false)
    @Builder.Default
    private Boolean isDeleted = false;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
