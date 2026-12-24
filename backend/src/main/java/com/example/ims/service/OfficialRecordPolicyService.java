package com.example.ims.service;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.repository.ElectronicSignatureRepository;
import com.example.ims.repository.OfficialRecordPolicyRepository;
import com.example.ims.repository.Part11AssessmentItemRepository;
import com.example.ims.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 공식 원본 보존 정책 및 21 CFR Part 11 전자서명/적합성 관리 서비스.
 *
 * <p>[기능 정의]
 * 21 CFR Part 11 전자서명 생성·조회·철회, Part 11 적합성 자가평가 매트릭스 관리,
 * 공식 원본 보존 정책(DEC-01) 관리 및 종합 KPI 지표를 제공한다.</p>
 *
 * <p>[주요 역할]
 * - 비밀번호 재인증({@code PasswordEncoder}) 및 SHA-256 무결성 해시·서명 매니페스트 JSON 기반 전자서명 발행 및 철회
 * - 21 CFR Part 11 (§11.10~§11.200) 자가평가 항목 CRUD 및 기본 8개 항목 시딩
 * - 공식 원본(HYBRID / ELECTRONIC_ONLY) 보존 연한·폐기 절차 정책 CRUD 및 기본 6개 정책 시딩
 * - 전자서명 건수, Part 11 준수율, 하이브리드 정책 비율 등 종합 KPI 산출</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 클래스 레벨 {@code @Transactional(readOnly = true)} 적용, 쓰기 및 시딩 메서드에 {@code @Transactional} 적용
 * - 전자서명 발행 시 대리 서명 방지를 위해 계정 비밀번호 2차 재인증 필수 검증
 * - 초기 데이터 시딩({@code ensureDefaultsLoaded})에 {@code synchronized} 적용</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link ElectronicSignatureRepository}, {@link Part11AssessmentItemRepository}, {@link OfficialRecordPolicyRepository}, {@link UserRepository}, {@link PasswordEncoder}, {@link ObjectMapper}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class OfficialRecordPolicyService {

    private final ElectronicSignatureRepository signatureRepository;
    private final Part11AssessmentItemRepository part11Repository;
    private final OfficialRecordPolicyRepository policyRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final SignatureContentResolver contentResolver;
    private final AuditLogService auditLogService;
    private final SignaturePermission signaturePermission;

    private static final String CONTENT_SCHEME = "SERVER_HMAC_V2";

    @org.springframework.beans.factory.annotation.Value("${APP_AUDIT_HMAC_KEY:}")
    private String hmacKey;

    /** 화면에서 서명 버튼과 문서 유형을 고를 때 쓴다. */
    public List<String> getSignableTypes(String username) {
        return userRepository.findByUsername(username)
                .map(signaturePermission::signableTypes)
                .orElse(List.of());
    }

    // =========================================================================
    // 1. 21 CFR Part 11 전자서명 생성 & 재인증 가드
    // =========================================================================

    /**
     * 서명자 비밀번호 재인증 및 SHA-256 무결성 해시 검증을 거쳐 21 CFR Part 11 전자서명을 생성한다.
     *
     * @param req       전자서명 요청 DTO
     * @param username  서명자 계정명
     * @param clientIp  클라이언트 IP 주소
     * @param userAgent 클라이언트 User-Agent
     * @return 생성된 {@link ElectronicSignatureResponse}
     * @throws IllegalArgumentException 서명자 계정이 없거나 비밀번호 재인증에 실패한 경우
     */
    @Transactional
    public ElectronicSignatureResponse createSignature(
            ElectronicSignatureRequest req,
            String username,
            String clientIp,
            String userAgent) {

        log.info("[E-SIGN] Attempting electronic signature for documentType={}, targetId={}, meaning={} by user={}",
                req.getDocumentType(), req.getTargetId(), req.getSignatureMeaning(), username);

        // [Guard 1] 21 CFR Part 11 §11.200 재인증 (2-Factor/Password) 검증
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("서명자 사용자 계정을 찾을 수 없습니다: " + username));

        // 서명 권한은 비밀번호 확인과 문서 조회보다 먼저 판정한다.
        if (!signaturePermission.canSign(user, req.getDocumentType())) {
            throw new org.springframework.security.access.AccessDeniedException("이 문서에 전자서명할 권한이 없습니다.");
        }

        if (!passwordEncoder.matches(req.getPassword(), user.getPassword())) {
            log.warn("[E-SIGN GUARD] Re-authentication failed for user={} on targetId={}", username, req.getTargetId());
            throw new IllegalArgumentException("21 CFR Part 11 §11.200 재인증 실패: 전자서명 비밀번호가 일치하지 않습니다. 대리 서명 방지를 위해 본인 확인이 필수입니다.");
        }

        // 문서 내용은 클라이언트가 보낸 값이 아니라 서버가 DB에서 읽은 값으로 결속한다. (2-6)
        if (!contentResolver.supports(req.getDocumentType())) {
            throw new IllegalArgumentException("전자서명을 지원하지 않는 문서 유형입니다: " + req.getDocumentType());
        }
        SignatureContentResolver.Snapshot target = contentResolver.load(req.getDocumentType(), req.getTargetId())
                .orElseThrow(() -> new IllegalArgumentException("서명 대상 문서를 찾을 수 없습니다. (ID: " + req.getTargetId() + ")"));

        // DB 저장 정밀도와 무관하게 해시가 재현되도록 밀리초까지만 남긴다.
        LocalDateTime now = LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS);
        String datePrefix = now.format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String randomSuffix = UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        String signatureNumber = "SIG-" + datePrefix + "-" + randomSuffix;

        String signerFullName = user.getName() != null ? user.getName() : username;
        String signerDepartment = user.getDepartment() != null ? user.getDepartment() : "품질경영본부";
        String signerRole = user.getPosition() != null ? user.getPosition() : (user.getRole() != null ? user.getRole() : "책임자");

        // [Guard 2] 문서 내용 SHA-256 해시 및 서명 무결성 해시 생성
        String contentHash = computeSha256(target.content());
        String signatureHash = computeSignatureHmac(buildSignatureRawData(
                signatureNumber, username, req.getDocumentType(), req.getTargetId(), req.getSignatureMeaning(), now,
                contentHash, CONTENT_SCHEME, signerFullName, signerDepartment, signerRole, req.getSignatureReason()));

        // 21 CFR §11.50 서명 매니페스트 JSON 생성
        Map<String, Object> manifestMap = new LinkedHashMap<>();
        manifestMap.put("signatureNumber", signatureNumber);
        manifestMap.put("documentType", req.getDocumentType());
        manifestMap.put("targetId", req.getTargetId());
        manifestMap.put("targetNumber", target.number());
        manifestMap.put("targetTitle", target.title());
        manifestMap.put("signerUsername", username);
        manifestMap.put("signerFullName", signerFullName);
        manifestMap.put("signerDepartment", signerDepartment);
        manifestMap.put("signerRole", signerRole);
        manifestMap.put("signatureMeaning", req.getSignatureMeaning().name());
        manifestMap.put("signatureMeaningDescription", req.getSignatureMeaning().getDescription());
        manifestMap.put("signatureReason", req.getSignatureReason());
        manifestMap.put("signedAt", now.toString());
        manifestMap.put("clientIp", clientIp);
        manifestMap.put("reauthMethod", req.getReauthMethod() != null ? req.getReauthMethod().name() : SignatureReauthMethod.PASSWORD.name());
        manifestMap.put("contentHash", contentHash);
        manifestMap.put("contentHashScheme", CONTENT_SCHEME);
        manifestMap.put("signatureHash", signatureHash);
        manifestMap.put("legalStatement", "본 전자서명은 21 CFR Part 11 및 전자서명법에 따라 수기 서명과 법적으로 동등한 효력을 가집니다.");

        String manifestJson = "";
        try {
            manifestJson = objectMapper.writeValueAsString(manifestMap);
        } catch (Exception e) {
            log.error("[E-SIGN] Failed to serialize manifest JSON", e);
            manifestJson = "{}";
        }

        ElectronicSignature signature = ElectronicSignature.builder()
                .signatureNumber(signatureNumber)
                .documentType(req.getDocumentType())
                .targetId(req.getTargetId())
                .targetNumber(target.number())
                .targetTitle(target.title())
                .signerUsername(username)
                .signerFullName(signerFullName)
                .signerDepartment(signerDepartment)
                .signerRole(signerRole)
                .signatureMeaning(req.getSignatureMeaning())
                .signatureReason(req.getSignatureReason())
                .signedAt(now)
                .ipAddress(clientIp)
                .userAgent(userAgent)
                .reauthMethod(req.getReauthMethod() != null ? req.getReauthMethod() : SignatureReauthMethod.PASSWORD)
                .contentHash(contentHash)
                .contentHashScheme(CONTENT_SCHEME)
                .signatureHash(signatureHash)
                .manifestJson(manifestJson)
                .isRevoked(false)
                .requiresResign(false)
                .build();

        ElectronicSignature saved = signatureRepository.save(signature);
        audit(saved, "ESIGN", username, "전자서명 발행: " + saved.getSignatureNumber(),
                "documentType=" + saved.getDocumentType() + ", targetId=" + saved.getTargetId()
                        + ", contentHash=" + contentHash + ", signatureHash=" + signatureHash);
        log.info("[E-SIGN-CREATED] Successfully issued electronic signature: {} for target: {} [{}] by {}",
                saved.getSignatureNumber(), saved.getTargetNumber(), saved.getDocumentType(), username);

        return toSignatureResponse(saved);
    }

    /**
     * 전체 전자서명 이력을 서명 일시 내림차순으로 조회한다.
     *
     * @return 전자서명 응답 DTO 목록
     */
    public List<ElectronicSignatureResponse> getAllSignatures() {
        return signatureRepository.findAllByOrderBySignedAtDesc().stream()
                .map(this::toSignatureResponse)
                .collect(Collectors.toList());
    }

    /**
     * 특정 문서 유형 및 대상 ID에 귀속된 전자서명 이력을 조회한다.
     *
     * @param documentType 문서 유형
     * @param targetId     대상 레코드 ID
     * @return 해당 문서의 전자서명 응답 DTO 목록
     */
    public List<ElectronicSignatureResponse> getSignaturesByTarget(String documentType, Long targetId) {
        return signatureRepository.findByDocumentTypeAndTargetIdOrderBySignedAtDesc(documentType, targetId).stream()
                .map(this::toSignatureResponse)
                .collect(Collectors.toList());
    }

    /**
     * 전자서명 ID로 단건 상세 정보를 조회한다.
     *
     * @param id 전자서명 ID
     * @return 조회된 {@link ElectronicSignatureResponse}
     * @throws IllegalArgumentException 전자서명 기록을 찾을 수 없는 경우
     */
    public ElectronicSignatureResponse getSignatureById(Long id) {
        ElectronicSignature sig = signatureRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("전자서명 기록을 찾을 수 없습니다: " + id));
        return toSignatureResponse(sig);
    }

    /**
     * 기존 전자서명을 철회(Revoke) 상태로 전환하고 철회 사유 및 일시를 기록한다.
     *
     * @param id       전자서명 ID
     * @param reason   철회 사유
     * @param username 철회 처리자 계정명
     * @return 철회 처리된 {@link ElectronicSignatureResponse}
     * @throws IllegalArgumentException 전자서명 기록을 찾을 수 없는 경우
     */
    @Transactional
    public ElectronicSignatureResponse revokeSignature(Long id, String reason, String username) {
        ElectronicSignature sig = signatureRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("전자서명 기록을 찾을 수 없습니다: " + id));

        sig.setIsRevoked(true);
        sig.setRevokedAt(LocalDateTime.now());
        sig.setRevokedBy(username);
        sig.setRevocationReason(reason);
        audit(sig, "ESIGN_REVOKE", username, "전자서명 철회: " + sig.getSignatureNumber(), "reason=" + reason);

        log.warn("[E-SIGN-REVOKED] Revoked signature: {} by {} reason: {}", sig.getSignatureNumber(), username, reason);
        return toSignatureResponse(sig);
    }

    /**
     * 저장된 해시와 현재 DB의 문서 내용을 다시 계산해 전자서명 무결성을 검증한다. (2-6)
     *
     * @param id 전자서명 ID
     * @return 검증 결과(integrityStatus)가 포함된 {@link ElectronicSignatureResponse}
     */
    public ElectronicSignatureResponse verifySignature(Long id) {
        return getSignatureById(id);
    }

    /**
     * 서명 완료된 문서가 수정될 때 해당 문서에 연결된 유효 전자서명을 모두 무효화하고 재서명 필요 표시를 남긴다. (P2-6)
     *
     * @param documentType 문서 유형
     * @param targetId     대상 문서 ID
     * @param reason       무효화 사유
     * @param username     수정자 계정명
     * @return 무효화된 전자서명 건수
     */
    @Transactional
    public int invalidateSignaturesForDocument(String documentType, Long targetId, String reason, String username) {
        List<ElectronicSignature> signatures = signatureRepository
                .findByDocumentTypeAndTargetIdOrderBySignedAtDesc(documentType, targetId);
        int count = 0;
        LocalDateTime now = LocalDateTime.now();
        for (ElectronicSignature sig : signatures) {
            if (!Boolean.TRUE.equals(sig.getIsRevoked())) {
                sig.setIsRevoked(true);
                sig.setRequiresResign(true);
                sig.setRevokedAt(now);
                sig.setRevokedBy(username);
                sig.setRevocationReason(reason != null && !reason.isBlank() ? reason : "문서 수정으로 인한 기존 서명 자동 무효화");
                signatureRepository.save(sig);
                count++;
            }
        }
        if (count > 0) {
            log.warn("[E-SIGN-INVALIDATED] Invalidated {} signature(s) for documentType={}, targetId={} by {}",
                    count, documentType, targetId, username);
        }
        return count;
    }

    private String buildSignatureRawData(
            String signatureNumber,
            String username,
            String documentType,
            Long targetId,
            SignatureMeaning meaning,
            LocalDateTime signedAt,
            String contentHash,
            String scheme,
            String signerFullName,
            String signerDepartment,
            String signerRole,
            String reason) {
        return String.format("%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s|%s",
                nullToEmpty(signatureNumber),
                nullToEmpty(username),
                nullToEmpty(documentType),
                targetId != null ? targetId : "",
                meaning != null ? meaning : "",
                signedAt != null ? signedAt : "",
                nullToEmpty(contentHash),
                nullToEmpty(scheme),
                nullToEmpty(signerFullName),
                nullToEmpty(signerDepartment),
                nullToEmpty(signerRole),
                nullToEmpty(reason));
    }

    /** DB 쓰기 권한만으로는 해시를 다시 만들 수 없도록 서버 키를 쓴다. prod 키 필수 여부는 AuditLogService 가 검사한다. */
    private String computeSignatureHmac(String data) {
        String key = hmacKey != null && !hmacKey.isBlank() ? hmacKey : "non-prod-signature-key";
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(("esign|" + data).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("전자서명 해시를 계산할 수 없습니다.", e);
        }
    }

    private String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private SignatureIntegrityStatus integrityStatus(ElectronicSignature s) {
        if (Boolean.TRUE.equals(s.getIsRevoked()) || Boolean.TRUE.equals(s.getRequiresResign())) {
            return SignatureIntegrityStatus.REVOKED;
        }
        // 서버 내용에 결속되기 전의 서명은 검증할 근거가 없으므로 변조라고 판정하지 않는다.
        if (s.getContentHashScheme() == null) {
            // 새 방식 서명의 방식 값만 지워 검사를 피하는 것을 막는다.
            return s.getManifestJson() != null && s.getManifestJson().contains("\"contentHashScheme\"")
                    ? SignatureIntegrityStatus.TAMPERED
                    : SignatureIntegrityStatus.LEGACY;
        }
        String expected = computeSignatureHmac(buildSignatureRawData(
                s.getSignatureNumber(), s.getSignerUsername(), s.getDocumentType(), s.getTargetId(),
                s.getSignatureMeaning(), s.getSignedAt(), s.getContentHash(), s.getContentHashScheme(),
                s.getSignerFullName(), s.getSignerDepartment(), s.getSignerRole(), s.getSignatureReason()));
        if (!sameHash(expected, s.getSignatureHash())) {
            return SignatureIntegrityStatus.TAMPERED;
        }
        return contentResolver.load(s.getDocumentType(), s.getTargetId())
                .map(target -> sameHash(computeSha256(target.content()), s.getContentHash())
                        ? SignatureIntegrityStatus.VALID
                        : SignatureIntegrityStatus.CONTENT_CHANGED)
                .orElse(SignatureIntegrityStatus.TARGET_MISSING);
    }

    private boolean sameHash(String expected, String actual) {
        return actual != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
    }

    private void audit(ElectronicSignature sig, String action, String username, String description, String detail) {
        auditLogService.log("ELECTRONIC_SIGNATURE", sig.getId(), action, username, null, username, null, null,
                description, null, detail);
    }

    // =========================================================================
    // 2. 21 CFR Part 11 적합성 자가평가 매트릭스
    // =========================================================================

    /**
     * 21 CFR Part 11 적합성 자가평가 항목 전체를 표시 순서대로 조회한다. 항목이 없으면 기본 항목을 시딩한다.
     *
     * @return Part 11 자가평가 항목 응답 DTO 목록
     */
    public List<Part11AssessmentItemResponse> getAllPart11Assessments() {
        return part11Repository.findAllByOrderByDisplayOrderAsc().stream()
                .map(this::toPart11Response)
                .collect(Collectors.toList());
    }

    /**
     * 신규 21 CFR Part 11 자가평가 항목을 등록한다.
     *
     * @param req      평가 항목 생성 요청 DTO
     * @param username 등록자 계정명
     * @return 생성된 {@link Part11AssessmentItemResponse}
     */
    @Transactional
    public Part11AssessmentItemResponse createPart11Assessment(Part11AssessmentItemRequest req, String username) {
        Part11AssessmentItem item = Part11AssessmentItem.builder()
                .sectionCode(req.getSectionCode())
                .requirementTitle(req.getRequirementTitle())
                .regulatoryStandard(req.getRegulatoryStandard() != null ? req.getRegulatoryStandard() : "21 CFR Part 11 / EU Annex 11")
                .requirementDetails(req.getRequirementDetails())
                .complianceStatus(req.getComplianceStatus())
                .implementationSummary(req.getImplementationSummary())
                .evidenceDocument(req.getEvidenceDocument())
                .assessedBy(req.getAssessedBy() != null ? req.getAssessedBy() : username)
                .assessedDate(req.getAssessedDate() != null ? req.getAssessedDate() : LocalDate.now())
                .verifiedBy(req.getVerifiedBy())
                .displayOrder(req.getDisplayOrder() != null ? req.getDisplayOrder() : 99)
                .build();

        return toPart11Response(part11Repository.save(item));
    }

    /**
     * 기존 21 CFR Part 11 자가평가 항목을 수정한다.
     *
     * @param id       평가 항목 ID
     * @param req      평가 항목 수정 요청 DTO
     * @param username 수정자 계정명
     * @return 수정된 {@link Part11AssessmentItemResponse}
     * @throws IllegalArgumentException 평가 항목을 찾을 수 없는 경우
     */
    @Transactional
    public Part11AssessmentItemResponse updatePart11Assessment(Long id, Part11AssessmentItemRequest req, String username) {
        Part11AssessmentItem item = part11Repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("평가 항목을 찾을 수 없습니다: " + id));

        item.setSectionCode(req.getSectionCode());
        item.setRequirementTitle(req.getRequirementTitle());
        item.setRegulatoryStandard(req.getRegulatoryStandard());
        item.setRequirementDetails(req.getRequirementDetails());
        item.setComplianceStatus(req.getComplianceStatus());
        item.setImplementationSummary(req.getImplementationSummary());
        item.setEvidenceDocument(req.getEvidenceDocument());
        item.setAssessedBy(req.getAssessedBy() != null ? req.getAssessedBy() : username);
        item.setAssessedDate(req.getAssessedDate() != null ? req.getAssessedDate() : LocalDate.now());
        item.setVerifiedBy(req.getVerifiedBy());
        if (req.getDisplayOrder() != null) {
            item.setDisplayOrder(req.getDisplayOrder());
        }

        return toPart11Response(item);
    }

    /**
     * 21 CFR Part 11 자가평가 항목을 삭제한다.
     *
     * @param id 평가 항목 ID
     * @throws IllegalArgumentException 평가 항목을 찾을 수 없는 경우
     */
    @Transactional
    public void deletePart11Assessment(Long id) {
        Part11AssessmentItem item = part11Repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("평가 항목을 찾을 수 없습니다: " + id));
        part11Repository.delete(item);
    }

    // =========================================================================
    // 3. 공식 원본 및 보존 관리 정책 (DEC-01)
    // =========================================================================

    /**
     * 전체 공식 원본 및 보존 정책 목록을 정책 코드 오름차순으로 조회한다. 정책이 없으면 기본 정책을 시딩한다.
     *
     * @return 공식 원본 정책 응답 DTO 목록
     */
    public List<OfficialRecordPolicyResponse> getAllPolicies() {
        return policyRepository.findAllByOrderByPolicyCodeAsc().stream()
                .map(this::toPolicyResponse)
                .collect(Collectors.toList());
    }

    /**
     * 신규 공식 원본 및 보존 정책을 등록한다.
     *
     * @param req      정책 생성 요청 DTO
     * @param username 승인/등록자 계정명
     * @return 생성된 {@link OfficialRecordPolicyResponse}
     */
    @Transactional
    public OfficialRecordPolicyResponse createPolicy(OfficialRecordPolicyRequest req, String username) {
        OfficialRecordPolicy policy = OfficialRecordPolicy.builder()
                .policyCode(req.getPolicyCode())
                .policyTitle(req.getPolicyTitle())
                .recordCategory(req.getRecordCategory())
                .officialOriginalType(req.getOfficialOriginalType())
                .storageFormat(req.getStorageFormat())
                .retentionPeriodYears(req.getRetentionPeriodYears())
                .retentionPeriodCriteria(req.getRetentionPeriodCriteria())
                .legalBasis(req.getLegalBasis())
                .disposalProcedure(req.getDisposalProcedure())
                .isHybridSignedPaperRequired(req.getIsHybridSignedPaperRequired() != null ? req.getIsHybridSignedPaperRequired() : false)
                .isActive(req.getIsActive() != null ? req.getIsActive() : true)
                .effectiveDate(req.getEffectiveDate() != null ? req.getEffectiveDate() : LocalDate.now())
                .approvedBy(req.getApprovedBy() != null ? req.getApprovedBy() : username)
                .build();

        return toPolicyResponse(policyRepository.save(policy));
    }

    /**
     * 기존 공식 원본 및 보존 정책을 수정한다.
     *
     * @param id       정책 ID
     * @param req      정책 수정 요청 DTO
     * @param username 승인/수정자 계정명
     * @return 수정된 {@link OfficialRecordPolicyResponse}
     * @throws IllegalArgumentException 정책을 찾을 수 없는 경우
     */
    @Transactional
    public OfficialRecordPolicyResponse updatePolicy(Long id, OfficialRecordPolicyRequest req, String username) {
        OfficialRecordPolicy policy = policyRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("공식 원본 정책을 찾을 수 없습니다: " + id));

        policy.setPolicyCode(req.getPolicyCode());
        policy.setPolicyTitle(req.getPolicyTitle());
        policy.setRecordCategory(req.getRecordCategory());
        policy.setOfficialOriginalType(req.getOfficialOriginalType());
        policy.setStorageFormat(req.getStorageFormat());
        policy.setRetentionPeriodYears(req.getRetentionPeriodYears());
        policy.setRetentionPeriodCriteria(req.getRetentionPeriodCriteria());
        policy.setLegalBasis(req.getLegalBasis());
        policy.setDisposalProcedure(req.getDisposalProcedure());
        if (req.getIsHybridSignedPaperRequired() != null) {
            policy.setIsHybridSignedPaperRequired(req.getIsHybridSignedPaperRequired());
        }
        if (req.getIsActive() != null) {
            policy.setIsActive(req.getIsActive());
        }
        policy.setEffectiveDate(req.getEffectiveDate());
        policy.setApprovedBy(req.getApprovedBy() != null ? req.getApprovedBy() : username);

        return toPolicyResponse(policy);
    }

    /**
     * 공식 원본 및 보존 정책을 삭제한다.
     *
     * @param id 정책 ID
     * @throws IllegalArgumentException 정책을 찾을 수 없는 경우
     */
    @Transactional
    public void deletePolicy(Long id) {
        OfficialRecordPolicy policy = policyRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("공식 원본 정책을 찾을 수 없습니다: " + id));
        policyRepository.delete(policy);
    }

    // =========================================================================
    // 4. 공식 원본 및 전자서명 종합 KPI 지표
    // =========================================================================

    /**
     * 공식 원본 및 전자서명 종합 KPI(총 서명 수, 품질책임자 서명 수, Part 11 준수율, 활성 정책 수, 하이브리드 비율)를 산출한다.
     *
     * @return 종합 KPI 응답 DTO
     */
    public OfficialRecordsKpiResponse getKpi() {
        long totalSignatures = signatureRepository.count();
        long qualityAuthSignatures = signatureRepository.countBySignatureMeaning(SignatureMeaning.QUALITY_AUTHORITY);

        long totalAssessments = part11Repository.count();
        long compliantAssessments = part11Repository.countByComplianceStatus(Part11ComplianceStatus.COMPLIANT);
        double part11Rate = totalAssessments > 0 ? ((double) compliantAssessments / totalAssessments) * 100.0 : 100.0;
        part11Rate = Math.round(part11Rate * 10.0) / 10.0;

        long activePolicies = policyRepository.countByIsActiveTrue();
        long hybridPolicies = policyRepository.countByOfficialOriginalType(OfficialOriginalType.HYBRID);
        long totalPolicies = policyRepository.count();
        double hybridRate = totalPolicies > 0 ? ((double) hybridPolicies / totalPolicies) * 100.0 : 0.0;
        hybridRate = Math.round(hybridRate * 10.0) / 10.0;

        // 서명 무결성 유효율: 검증 대상(철회·이전 방식 제외) 중 VALID 비율
        List<SignatureIntegrityStatus> checked = signatureRepository.findAll().stream()
                .map(this::integrityStatus)
                .filter(status -> status != SignatureIntegrityStatus.REVOKED && status != SignatureIntegrityStatus.LEGACY)
                .toList();
        double integrityRate = checked.isEmpty() ? 100.0
                : Math.round(checked.stream().filter(status -> status == SignatureIntegrityStatus.VALID).count()
                        * 1000.0 / checked.size()) / 10.0;

        return OfficialRecordsKpiResponse.builder()
                .totalSignatures(totalSignatures)
                .qualityAuthoritySignatures(qualityAuthSignatures)
                .part11ComplianceRate(part11Rate)
                .activePolicies(activePolicies)
                .hybridPolicyRate(hybridRate)
                .integrityValidRate(integrityRate)
                .build();
    }

    /**
     * 기본 Part 11 자가평가 항목 및 공식 원본 정책이 비어 있을 경우 초기 데이터를 동기화하여 적재한다.
     */
    @Transactional
    public synchronized void ensureDefaultsLoaded() {
        if (part11Repository.count() == 0) {
            initDefaultPart11Items();
        }
        if (policyRepository.count() == 0) {
            initDefaultPolicies();
        }
    }

    /**
     * 21 CFR Part 11 기본 8개 적합성 자가평가 항목을 초기화한다.
     */
    @Transactional
    public void initDefaultPart11Items() {
        if (part11Repository.count() > 0) return;
        List<Part11AssessmentItem> items = List.of(
                Part11AssessmentItem.builder()
                        .sectionCode("§11.10(a)")
                        .requirementTitle("컴퓨터화 시스템 밸리데이션(CSV)")
                        .regulatoryStandard("21 CFR Part 11")
                        .requirementDetails("정확성, 신뢰성, 일관된 성능을 보장하기 위한 시스템 검증 수행 의무")
                        .complianceStatus(Part11ComplianceStatus.COMPLIANT)
                        .implementationSummary("소프트웨어 수명주기 전 단계에 걸친 IQ/OQ/PQ 프로토콜 검증 및 통합 회귀 테스트 프레임워크 운영 (39건 100% 통과)")
                        .evidenceDocument("SOP-CSV-01, V131~V146 회귀 테스트")
                        .assessedBy("admin")
                        .assessedDate(LocalDate.now())
                        .verifiedBy("대표이사 홍길동")
                        .displayOrder(1)
                        .build(),
                Part11AssessmentItem.builder()
                        .sectionCode("§11.10(b)")
                        .requirementTitle("기록 사본 생성 및 가독성 보장")
                        .regulatoryStandard("21 CFR Part 11")
                        .requirementDetails("규제기관 조사관의 검토 및 검사를 위해 정확하고 완전한 기록 사본을 인쇄 및 화면 조회할 수 있어야 함")
                        .complianceStatus(Part11ComplianceStatus.COMPLIANT)
                        .implementationSummary("화면 뷰어 및 CSV 내보내기 기능 전 모듈 기본 제공, 하이브리드 인쇄용 21 CFR §11.50 서명 매니페스트 블록 자동 출력")
                        .evidenceDocument("SOP-DEC-01 §5.2, Manifest Viewer")
                        .assessedBy("admin")
                        .assessedDate(LocalDate.now())
                        .verifiedBy("품질책임자 김품질")
                        .displayOrder(2)
                        .build(),
                Part11AssessmentItem.builder()
                        .sectionCode("§11.10(c)")
                        .requirementTitle("시간 스탬프 감사추적(Audit Trail)")
                        .regulatoryStandard("21 CFR Part 11")
                        .requirementDetails("작업자의 기록 생성, 수정, 삭제 일시를 컴퓨터 생성 시간 스탬프로 독립적이고 안전하게 추적 기록")
                        .complianceStatus(Part11ComplianceStatus.COMPLIANT)
                        .implementationSummary("Spring Transaction 동기 커밋 기반 audit_logs 테이블 운영 (유실률 0%), SHA-256 record_hash 무결성 검증, 물리 삭제 원천 금지")
                        .evidenceDocument("V132 감사추적, AuditTrailService")
                        .assessedBy("admin")
                        .assessedDate(LocalDate.now())
                        .verifiedBy("대표이사 홍길동")
                        .displayOrder(3)
                        .build(),
                Part11AssessmentItem.builder()
                        .sectionCode("§11.10(d)")
                        .requirementTitle("시스템 접근 통제(Access Control)")
                        .regulatoryStandard("21 CFR Part 11")
                        .requirementDetails("인가된 개인으로 시스템 접근을 제한하기 위한 권한별 보안 통제")
                        .complianceStatus(Part11ComplianceStatus.COMPLIANT)
                        .implementationSummary("Spring Security RBAC 기반 역할/권한(Role/Permission) 2계층 인가, OriginRefererGuardFilter(DEC-08) 비인가 접근 차단")
                        .evidenceDocument("DEC-08, SecurityConfig, DynamicRBAC")
                        .assessedBy("admin")
                        .assessedDate(LocalDate.now())
                        .verifiedBy("품질책임자 김품질")
                        .displayOrder(4)
                        .build(),
                Part11AssessmentItem.builder()
                        .sectionCode("§11.10(e)")
                        .requirementTitle("감사추적의 독립성 및 보존")
                        .regulatoryStandard("21 CFR Part 11")
                        .requirementDetails("감사추적 기록은 기존 기록을 덮어쓰지 않고 영구 보존되어야 하며 작업자가 수정할 수 없어야 함")
                        .complianceStatus(Part11ComplianceStatus.COMPLIANT)
                        .implementationSummary("감사추적 테이블에 대한 UPDATE/DELETE 쿼리 차단, DB 레벨 감사추적 10년 법정보존 파티셔닝 정책 적용")
                        .evidenceDocument("V131 Flyway 보존정책, DEC-06")
                        .assessedBy("admin")
                        .assessedDate(LocalDate.now())
                        .verifiedBy("대표이사 홍길동")
                        .displayOrder(5)
                        .build(),
                Part11AssessmentItem.builder()
                        .sectionCode("§11.50")
                        .requirementTitle("전자서명 매니페스트(Signature Manifestations)")
                        .regulatoryStandard("21 CFR Part 11")
                        .requirementDetails("인쇄본 및 화면 표시에 서명자 성명, 서명 일시, 서명 사유/의미(작성, 검토, 승인 등)가 명확히 결합 표기되어야 함")
                        .complianceStatus(Part11ComplianceStatus.COMPLIANT)
                        .implementationSummary("전자서명 발행 시 JSON 서명 매니페스트 생성 및 화면/인쇄 시 서명자/일시/의도(Author/Reviewer/Approver)/해시 강제 표기")
                        .evidenceDocument("ElectronicSignature, SOP-DEC-01")
                        .assessedBy("admin")
                        .assessedDate(LocalDate.now())
                        .verifiedBy("품질책임자 김품질")
                        .displayOrder(6)
                        .build(),
                Part11AssessmentItem.builder()
                        .sectionCode("§11.70")
                        .requirementTitle("전자서명 결합(Signature Linking)")
                        .regulatoryStandard("21 CFR Part 11")
                        .requirementDetails("전자서명은 해당 전자기록과 분리 불가능하게 결합되어 위조, 복사, 전용되지 않아야 함")
                        .complianceStatus(Part11ComplianceStatus.COMPLIANT)
                        .implementationSummary("대상 레코드 ID 및 본문 속성과 타임스탬프를 Salt로 결합한 SHA-256 무결성 해시를 서명 원장에 동기 저장")
                        .evidenceDocument("OfficialRecordPolicyService.createSignature")
                        .assessedBy("admin")
                        .assessedDate(LocalDate.now())
                        .verifiedBy("대표이사 홍길동")
                        .displayOrder(7)
                        .build(),
                Part11AssessmentItem.builder()
                        .sectionCode("§11.200")
                        .requirementTitle("전자서명 제어 및 2차 재인증")
                        .regulatoryStandard("21 CFR Part 11")
                        .requirementDetails("서명 시마다 사용자 인증(아이디 + 비밀번호 재인증)을 요구하여 타인에 의한 부정 서명 방지")
                        .complianceStatus(Part11ComplianceStatus.COMPLIANT)
                        .implementationSummary("전자서명 생성 모달에서 계정 비밀번호 재입력 강제 및 BCryptPasswordEncoder 일치 여부 실시간 가드 검증")
                        .evidenceDocument("validateReauthenticationGuard, Modal")
                        .assessedBy("admin")
                        .assessedDate(LocalDate.now())
                        .verifiedBy("품질책임자 김품질")
                        .displayOrder(8)
                        .build()
        );
        part11Repository.saveAll(items);
        log.info("[E-SIGN] Seeded {} 21 CFR Part 11 default assessment items", items.size());
    }

    /**
     * DEC-01 공식 원본 및 보존 관리 기본 6개 정책을 초기화한다.
     */
    @Transactional
    public void initDefaultPolicies() {
        if (policyRepository.count() > 0) return;
        List<OfficialRecordPolicy> policies = List.of(
                OfficialRecordPolicy.builder()
                        .policyCode("POL-REC-01")
                        .policyTitle("완제품 출하승인서 공식 원본 및 보존 규정")
                        .recordCategory(RecordCategory.RELEASE_RECORD)
                        .officialOriginalType(OfficialOriginalType.HYBRID)
                        .storageFormat("eQMS 전자기록 원장 + 품질책임자 수기 서명 완료 인쇄본 바인더")
                        .retentionPeriodYears(10)
                        .retentionPeriodCriteria("제조일로부터 10년 (의료기기 유효기간 + 2년 이상 보존)")
                        .legalBasis("의료기기법 제6조, ISO 13485 §4.2.5, DEC-01")
                        .disposalProcedure("품질책임자 승인 하에 분쇄 폐기 및 폐기확인서 3년 보존")
                        .isHybridSignedPaperRequired(true)
                        .isActive(true)
                        .effectiveDate(LocalDate.of(2026, 1, 1))
                        .approvedBy("대표이사 홍길동")
                        .build(),
                OfficialRecordPolicy.builder()
                        .policyCode("POL-REC-02")
                        .policyTitle("시정 및 예방조치(CAPA) 보고서 공식 원본 규정")
                        .recordCategory(RecordCategory.CAPA_RECORD)
                        .officialOriginalType(OfficialOriginalType.ELECTRONIC_ONLY)
                        .storageFormat("eQMS 암호화 전자 데이터베이스 + PDF/A 디지털 서명 아카이브")
                        .retentionPeriodYears(10)
                        .retentionPeriodCriteria("CAPA 종결 승인일로부터 10년 보존")
                        .legalBasis("21 CFR 820.100, ISO 13485 §8.5.2")
                        .disposalProcedure("보존 기한 만료 후 품질경영위원회 심의를 거쳐 영구 아카이브 이전")
                        .isHybridSignedPaperRequired(false)
                        .isActive(true)
                        .effectiveDate(LocalDate.of(2026, 1, 1))
                        .approvedBy("품질책임자 김품질")
                        .build(),
                OfficialRecordPolicy.builder()
                        .policyCode("POL-REC-03")
                        .policyTitle("내부심사 및 경영검토 회의록 보존 규정")
                        .recordCategory(RecordCategory.AUDIT_RECORD)
                        .officialOriginalType(OfficialOriginalType.HYBRID)
                        .storageFormat("eQMS 전자기록 + 최고경영자 날인 서명 회의록 원본")
                        .retentionPeriodYears(10)
                        .retentionPeriodCriteria("심사/검토 완료 보고일로부터 10년 보존")
                        .legalBasis("ISO 13485 §5.6, §8.2.4 / 21 CFR 820.20")
                        .disposalProcedure("10년 경과 시 폐기 목록 작성 후 최고경영자 승인 하에 소각/파기")
                        .isHybridSignedPaperRequired(true)
                        .isActive(true)
                        .effectiveDate(LocalDate.of(2026, 1, 1))
                        .approvedBy("대표이사 홍길동")
                        .build(),
                OfficialRecordPolicy.builder()
                        .policyCode("POL-REC-04")
                        .policyTitle("부적합품(NCR) 및 특채/폐기 보고서 규정")
                        .recordCategory(RecordCategory.NCR_RECORD)
                        .officialOriginalType(OfficialOriginalType.ELECTRONIC_ONLY)
                        .storageFormat("eQMS 전자 원장 + 첨부 시험성적서 일체")
                        .retentionPeriodYears(5)
                        .retentionPeriodCriteria("해당 제품 로트 최종 유효기간 만료 후 2년 (최소 5년)")
                        .legalBasis("ISO 13485 §8.3, 21 CFR 820.90")
                        .disposalProcedure("전자기록 보존 연한 만료 시 읽기 전용 콜드 스토리지 이전")
                        .isHybridSignedPaperRequired(false)
                        .isActive(true)
                        .effectiveDate(LocalDate.of(2026, 1, 1))
                        .approvedBy("품질책임자 김품질")
                        .build(),
                OfficialRecordPolicy.builder()
                        .policyCode("POL-REC-05")
                        .policyTitle("설비 적격성평가(IQ/OQ/PQ) 및 교정 성적서 규정")
                        .recordCategory(RecordCategory.FACILITY_RECORD)
                        .officialOriginalType(OfficialOriginalType.HYBRID)
                        .storageFormat("eQMS 설비 원장 + 국가공인 교정기관 원본 성적서")
                        .retentionPeriodYears(10)
                        .retentionPeriodCriteria("해당 설비 가동 기간 전체 + 설비 폐기 후 3년 보존")
                        .legalBasis("ISO 13485 §6.3, §7.6 / ISO 22716 §4, §5")
                        .disposalProcedure("설비 불용 처리 및 폐기 심의 의결 후 일괄 폐기")
                        .isHybridSignedPaperRequired(true)
                        .isActive(true)
                        .effectiveDate(LocalDate.of(2026, 1, 1))
                        .approvedBy("생산이사 박생산")
                        .build(),
                OfficialRecordPolicy.builder()
                        .policyCode("POL-REC-06")
                        .policyTitle("고객 불만 및 규제기관 이상사례 보고서 규정")
                        .recordCategory(RecordCategory.COMPLAINT_RECORD)
                        .officialOriginalType(OfficialOriginalType.ELECTRONIC_ONLY)
                        .storageFormat("eQMS 이상사례 원장 + 식약처/FDA 접수증 디지털 파일")
                        .retentionPeriodYears(10)
                        .retentionPeriodCriteria("불만 접수 및 종결일로부터 10년 보존")
                        .legalBasis("21 CFR 820.198, 화장품법 제5조의2, EU MDR Art.87")
                        .disposalProcedure("품질 및 안전성 데이터 장기 분석을 위해 영구 전자 보존 권고")
                        .isHybridSignedPaperRequired(false)
                        .isActive(true)
                        .effectiveDate(LocalDate.of(2026, 1, 1))
                        .approvedBy("품질책임자 김품질")
                        .build()
        );
        policyRepository.saveAll(policies);
        log.info("[E-SIGN] Seeded {} official record policies (DEC-01)", policies.size());
    }

    // =========================================================================
    // Helper Methods
    // =========================================================================

    /**
     * 입력 문자열의 SHA-256 다이제스트를 64자리 16진수 문자열로 계산한다.
     *
     * @param input 해싱할 원문 문자열
     * @return 16진수 SHA-256 해시 문자열
     * @throws RuntimeException SHA-256 알고리즘을 사용할 수 없는 경우
     */
    private String computeSha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] encodedHash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : encodedHash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    private ElectronicSignatureResponse toSignatureResponse(ElectronicSignature s) {
        SignatureIntegrityStatus status = integrityStatus(s);
        return ElectronicSignatureResponse.builder()
                .id(s.getId())
                .signatureNumber(s.getSignatureNumber())
                .documentType(s.getDocumentType())
                .targetId(s.getTargetId())
                .targetNumber(s.getTargetNumber())
                .targetTitle(s.getTargetTitle())
                .signerUsername(s.getSignerUsername())
                .signerFullName(s.getSignerFullName())
                .signerDepartment(s.getSignerDepartment())
                .signerRole(s.getSignerRole())
                .signatureMeaning(s.getSignatureMeaning())
                .signatureMeaningDescription(s.getSignatureMeaning() != null ? s.getSignatureMeaning().getDescription() : "")
                .signatureReason(s.getSignatureReason())
                .signedAt(s.getSignedAt())
                .ipAddress(s.getIpAddress())
                .userAgent(s.getUserAgent())
                .reauthMethod(s.getReauthMethod())
                .signatureHash(s.getSignatureHash())
                .contentHash(s.getContentHash())
                .manifestJson(s.getManifestJson())
                .isRevoked(s.getIsRevoked())
                .requiresResign(Boolean.TRUE.equals(s.getRequiresResign()) || status == SignatureIntegrityStatus.CONTENT_CHANGED)
                .revokedAt(s.getRevokedAt())
                .revokedBy(s.getRevokedBy())
                .revocationReason(s.getRevocationReason())
                .integrityStatus(status)
                .isIntegrityValid(status == SignatureIntegrityStatus.LEGACY ? null : status == SignatureIntegrityStatus.VALID)
                .contentHashScheme(s.getContentHashScheme())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .build();
    }

    private Part11AssessmentItemResponse toPart11Response(Part11AssessmentItem p) {
        return Part11AssessmentItemResponse.builder()
                .id(p.getId())
                .sectionCode(p.getSectionCode())
                .requirementTitle(p.getRequirementTitle())
                .regulatoryStandard(p.getRegulatoryStandard())
                .requirementDetails(p.getRequirementDetails())
                .complianceStatus(p.getComplianceStatus())
                .complianceStatusDescription(p.getComplianceStatus() != null ? p.getComplianceStatus().getDescription() : "")
                .implementationSummary(p.getImplementationSummary())
                .evidenceDocument(p.getEvidenceDocument())
                .assessedBy(p.getAssessedBy())
                .assessedDate(p.getAssessedDate())
                .verifiedBy(p.getVerifiedBy())
                .displayOrder(p.getDisplayOrder())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }

    private OfficialRecordPolicyResponse toPolicyResponse(OfficialRecordPolicy p) {
        return OfficialRecordPolicyResponse.builder()
                .id(p.getId())
                .policyCode(p.getPolicyCode())
                .policyTitle(p.getPolicyTitle())
                .recordCategory(p.getRecordCategory())
                .recordCategoryDescription(p.getRecordCategory() != null ? p.getRecordCategory().getDescription() : "")
                .officialOriginalType(p.getOfficialOriginalType())
                .officialOriginalTypeDescription(p.getOfficialOriginalType() != null ? p.getOfficialOriginalType().getDescription() : "")
                .storageFormat(p.getStorageFormat())
                .retentionPeriodYears(p.getRetentionPeriodYears())
                .retentionPeriodCriteria(p.getRetentionPeriodCriteria())
                .legalBasis(p.getLegalBasis())
                .disposalProcedure(p.getDisposalProcedure())
                .isHybridSignedPaperRequired(p.getIsHybridSignedPaperRequired())
                .isActive(p.getIsActive())
                .effectiveDate(p.getEffectiveDate())
                .approvedBy(p.getApprovedBy())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }
}
