package com.example.ims.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * [기능 정의] 21 CFR Part 11 및 ISO 13485 규제 대응용 불변 감사 추적(Audit Trail) 엔티티입니다.
 * [매핑 테이블명] `audit_logs`
 * [주요 연관관계(FK)] 없음 (`entityType` + `entityId` 논리 참조)
 * [감사/동시성 정책] SHA-256 변조 방지 해시(`record_hash`) 기록, 수정/삭제 불가 불변 로그
 */
@Entity
@Table(name = "audit_logs")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String entityType; // PRODUCT, MANUFACTURER, BRAND, etc.

    @Column(nullable = false)
    private Long entityId;

    @Column(nullable = false)
    private String action; // CREATE, UPDATE, DELETE, RESTORE

    @Column(nullable = false)
    private String modifier; // Login ID (for backward compatibility)

    private Long modifierId;
    private String modifierUsername;
    private String modifierName;
    private String modifierCompany;

    @CreationTimestamp
    private LocalDateTime modifiedAt;

    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String description; // Summary of changes

    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String oldValue;

    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String newValue;

    @Column(columnDefinition = "TEXT")
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.LONGVARCHAR)
    private String changeDetail;

    @Column(name = "record_hash", length = 64)
    private String recordHash; // 21 CFR Part 11 / ISO 13485 감사추적 변조 방지 해시

    /**
     * 감사 추적 레코드의 변조 방지를 위한 SHA-256 무결성 해시를 계산합니다.
     *
     * @param entityType  대상 엔티티 유형
     * @param entityId    대상 엔티티 ID
     * @param action      수행 작업(CREATE/UPDATE/DELETE/RESTORE)
     * @param modifier    변경자 계정명
     * @param modifiedAt  변경 일시
     * @param description 변경 요약 설명
     * @return 16진수 SHA-256 해시 문자열 (계산 실패 시 null)
     */
    public static String calculateHash(String entityType, Long entityId, String action, String modifier, LocalDateTime modifiedAt, String description) {
        try {
            // 1. 파이프(|) 구분자로 핵심 감사 필드를 직렬화해 SHA-256 다이제스트 생성
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            String data = (entityType != null ? entityType : "") + "|" +
                          (entityId != null ? entityId : "") + "|" +
                          (action != null ? action : "") + "|" +
                          (modifier != null ? modifier : "") + "|" +
                          (modifiedAt != null ? modifiedAt.toString() : "") + "|" +
                          (description != null ? description : "");
            byte[] hash = md.digest(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            // 2. 바이트 배열을 64자리 16진수 소문자 문자열로 변환
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }
}
