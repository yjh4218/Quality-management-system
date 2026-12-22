package com.example.ims.dto;

import com.example.ims.entity.SignatureMeaning;
import com.example.ims.entity.SignatureReauthMethod;
import lombok.*;

import java.time.LocalDateTime;

/**
 * [기능 정의] 21 CFR Part 11 전자서명 감사추적 및 무결성 검증 결과 응답 DTO
 * [사용 위치] ElectronicSignatureController 및 전자서명 이력 조회 모달
 * [주의사항] signatureHash와 isIntegrityValid를 통해 서명 위변조 여부를 확인 가능
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ElectronicSignatureResponse {

    /** 전자서명 레코드 ID */
    private Long id;
    /** 전자서명 고유 관리번호 */
    private String signatureNumber;
    /** 서명 대상 문서/모듈 유형 */
    private String documentType;
    /** 대상 레코드 ID */
    private Long targetId;
    /** 대상 문서 관리번호 */
    private String targetNumber;
    /** 대상 문서 제목 */
    private String targetTitle;
    /** 서명자 로그인 아이디 */
    private String signerUsername;
    /** 서명자 성명 */
    private String signerFullName;
    /** 서명자 소속 부서 */
    private String signerDepartment;
    /** 서명자 역할 */
    private String signerRole;
    /** 전자서명 의미 열거형 */
    private SignatureMeaning signatureMeaning;
    /** 전자서명 의미 한글 설명 */
    private String signatureMeaningDescription;
    /** 서명 사유 */
    private String signatureReason;
    /** 서명 일시 */
    private LocalDateTime signedAt;
    /** 서명 수행 클라이언트 IP */
    private String ipAddress;
    /** 서명 수행 브라우저 User-Agent */
    private String userAgent;
    /** 사용된 재인증 수단 */
    private SignatureReauthMethod reauthMethod;
    /** 서명 무결성 검증용 SHA-256 해시값 */
    private String signatureHash;
    /** 서명 시점 문서 내용 SHA-256 해시값 */
    private String contentHash;
    /** 서명 시점 문서 스냅샷 매니페스트 JSON */
    private String manifestJson;
    /** 서명 철회(무효화) 여부 */
    private Boolean isRevoked;
    /** 문서 수정으로 인한 재서명 필요 여부 */
    private Boolean requiresResign;
    /** 서명 철회 일시 */
    private LocalDateTime revokedAt;
    /** 서명 철회자 아이디 */
    private String revokedBy;
    /** 서명 철회 사유 */
    private String revocationReason;
    /** 서명 해시 무결성 검증 통과 여부 */
    private Boolean isIntegrityValid;
    private com.example.ims.entity.SignatureIntegrityStatus integrityStatus;
    private String contentHashScheme;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 수정 일시 */
    private LocalDateTime updatedAt;
}
