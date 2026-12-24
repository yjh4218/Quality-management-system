package com.example.ims.service;

import com.example.ims.entity.*;
import com.example.ims.repository.CustomDocumentTypeRepository;
import com.example.ims.repository.DocumentRequirementRepository;
import com.example.ims.repository.DocumentRequestLogRepository;
import com.example.ims.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * <p>마스터 품목 및 제조사 필수 품질서류 요청/제출 관리 서비스.</p>
 * <ul>
 *   <li>[기능 정의] 마스터 품목/제조사별 필수서류 요구조건(DocumentRequirement) 자동 초기화, 단건/일괄 보안 링크 이메일 발송, 일회성 업로드 토큰 검증 및 제출 완료(FULFILLED) 후속 주기 계산을 수행합니다.</li>
 *   <li>[주요 역할] 비회원 벤더 셀프 업로드를 위한 14일 유효 UUID 토큰 발급, 이메일 발송 로그 및 감사 로그 기록, 차기 갱신 예정일 계산을 담당합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] 조회(토큰 검증)는 {@code @Transactional(readOnly = true)}, 상태 변경 메서드는 {@code @Transactional}을 적용하며, 마스터 제품(isMaster=true) 여부 검증 및 1회용 토큰 만료 검증으로 보안 정합성을 보장합니다.</li>
 *   <li>[연관 컴포넌트] {@link DocumentRequirementRepository}, {@link DocumentRequestLogRepository}, {@link EmailService}, {@link AuditLogService}</li>
 * </ul>
 */
@Service
public class DocumentRequestService {

    private static final Logger log = LoggerFactory.getLogger(DocumentRequestService.class);

    private final DocumentRequirementRepository requirementRepository;
    private final DocumentRequestLogRepository requestLogRepository;
    private final CustomDocumentTypeRepository customDocumentTypeRepository;
    private final ProductRepository productRepository;
    private final EmailService emailService;
    private final AuditLogService auditLogService;
    private final RecipientGuard recipientGuard;
    private final com.example.ims.repository.ManufacturerRepository manufacturerRepository;

    /**
     * DocumentRequestService 생성자.
     *
     * @param requirementRepository        서류 요구조건 리포지토리
     * @param requestLogRepository         서류 요청 로그 리포지토리
     * @param customDocumentTypeRepository 커스텀 서류 유형 리포지토리
     * @param productRepository            품목 리포지토리
     * @param emailService                 이메일 발송 서비스
     * @param auditLogService              감사 로그 서비스
     */
    public DocumentRequestService(DocumentRequirementRepository requirementRepository,
                                   DocumentRequestLogRepository requestLogRepository,
                                   CustomDocumentTypeRepository customDocumentTypeRepository,
                                   ProductRepository productRepository,
                                   EmailService emailService,
                                   AuditLogService auditLogService,
                                   RecipientGuard recipientGuard,
                                   com.example.ims.repository.ManufacturerRepository manufacturerRepository) {
        this.requirementRepository = requirementRepository;
        this.requestLogRepository = requestLogRepository;
        this.customDocumentTypeRepository = customDocumentTypeRepository;
        this.productRepository = productRepository;
        this.emailService = emailService;
        this.auditLogService = auditLogService;
        this.recipientGuard = recipientGuard;
        this.manufacturerRepository = manufacturerRepository;
    }

    @Value("${app.frontend.url:http://localhost:5173}")
    private String frontendUrl;

    /**
     * 신규 마스터 제품 등록 시 기본 4종 필수서류 및 활성 커스텀 품목 서류 요구조건을 자동 생성합니다.
     *
     * @param product 대상 마스터 품목 엔티티
     */
    @Transactional
    public void initializeMasterProductRequirements(Product product) {
        if (product == null || !product.isMaster()) {
            return;
        }

        // 기본 4종 Enum 순회 등록
        for (DocumentEnumType type : DocumentEnumType.values()) {
            Optional<DocumentRequirement> existing = requirementRepository
                    .findByProductIdAndDocumentEnumType(product.getId(), type);
            if (existing.isEmpty()) {
                DocumentRequirement req = DocumentRequirement.builder()
                        .productId(product.getId())
                        .documentEnumType(type)
                        .status(DocumentStatus.PENDING)
                        .build();
                requirementRepository.save(req);
                log.info("[DOCUMENT] Auto created default product requirement: productId={}, docType={}", product.getId(), type);
            }
        }

        // 품목 범위의 커스텀 추가 서류가 등록되어 있다면 이 또한 자동 생성
        List<CustomDocumentType> customTypes = customDocumentTypeRepository.findByIsActiveTrue();
        for (CustomDocumentType customType : customTypes) {
            if (customType.getScope() == DocumentScope.PRODUCT) {
                Optional<DocumentRequirement> existingCustom = requirementRepository
                        .findByProductIdAndCustomDocumentTypeId(product.getId(), customType.getId());
                if (existingCustom.isEmpty()) {
                    DocumentRequirement req = DocumentRequirement.builder()
                            .productId(product.getId())
                            .customDocumentTypeId(customType.getId())
                            .status(DocumentStatus.PENDING)
                            .build();
                    requirementRepository.save(req);
                    log.info("[DOCUMENT] Auto created custom product requirement: productId={}, customTypeId={}", product.getId(), customType.getId());
                }
            }
        }
    }

    /**
     * 기존 DB의 모든 마스터 제품(isMaster=true)을 조회하여 4종 기본 서류 및 커스텀 서류 요구사항을 전수 동기화/생성합니다.
     *
     * @return 동기화 대상 마스터 제품 수
     */
    @Transactional
    public int syncAllMasterProductRequirements() {
        List<Product> masterProducts = productRepository.findByIsMasterTrue();
        if (masterProducts == null || masterProducts.isEmpty()) {
            masterProducts = productRepository.findByActiveTrue();
        }
        if (masterProducts == null || masterProducts.isEmpty()) {
            return 0;
        }

        List<CustomDocumentType> productCustomTypes = customDocumentTypeRepository.findByIsActiveTrue().stream()
                .filter(ct -> ct.getScope() == DocumentScope.PRODUCT)
                .toList();

        List<DocumentRequirement> existingAll = requirementRepository.findAll();
        java.util.Set<String> existingKeys = new java.util.HashSet<>(existingAll.size() * 2);
        for (DocumentRequirement r : existingAll) {
            if (r.getProductId() == null) continue;
            if (r.getDocumentEnumType() != null) {
                existingKeys.add("P:" + r.getProductId() + ":E:" + r.getDocumentEnumType().name());
            }
            if (r.getCustomDocumentTypeId() != null) {
                existingKeys.add("P:" + r.getProductId() + ":C:" + r.getCustomDocumentTypeId());
            }
        }

        List<DocumentRequirement> toCreate = new java.util.ArrayList<>();
        for (Product master : masterProducts) {
            if (master == null || !master.isMaster() || master.getId() == null) continue;
            Long pid = master.getId();
            for (DocumentEnumType type : DocumentEnumType.values()) {
                if (!existingKeys.contains("P:" + pid + ":E:" + type.name())) {
                    toCreate.add(DocumentRequirement.builder()
                            .productId(pid)
                            .documentEnumType(type)
                            .status(DocumentStatus.PENDING)
                            .build());
                }
            }
            for (CustomDocumentType customType : productCustomTypes) {
                if (!existingKeys.contains("P:" + pid + ":C:" + customType.getId())) {
                    toCreate.add(DocumentRequirement.builder()
                            .productId(pid)
                            .customDocumentTypeId(customType.getId())
                            .status(DocumentStatus.PENDING)
                            .build());
                }
            }
        }

        if (!toCreate.isEmpty()) {
            requirementRepository.saveAll(toCreate);
        }
        log.info("[DOCUMENT] Successfully synced requirements for {} master products (created {} new rows).",
                masterProducts.size(), toCreate.size());
        return masterProducts.size();
    }

    /**
     * 신규 커스텀 서류 종류 등록 시, Scope(PRODUCT/MANUFACTURER)에 맞게 기존 품목 또는 제조사에 서류 요구조건을 자동 생성합니다.
     *
     * @param customType 활성화된 커스텀 서류 유형 엔티티
     */
    @Transactional
    public void initializeCustomRequirementsForAllTargets(CustomDocumentType customType) {
        if (customType == null || !customType.getIsActive()) {
            return;
        }

        if (customType.getScope() == DocumentScope.PRODUCT) {
            // isMaster = true 인 모든 제품을 구함
            List<Product> masterProducts = productRepository.findByIsMasterTrue();
            List<DocumentRequirement> toSave = new ArrayList<>();
            for (Product prod : masterProducts) {
                Optional<DocumentRequirement> existing = requirementRepository
                        .findByProductIdAndCustomDocumentTypeId(prod.getId(), customType.getId());
                if (existing.isEmpty()) {
                    toSave.add(DocumentRequirement.builder()
                            .productId(prod.getId())
                            .customDocumentTypeId(customType.getId())
                            .status(DocumentStatus.PENDING)
                            .build());
                }
            }
            if (!toSave.isEmpty()) {
                requirementRepository.saveAll(toSave);
            }
        } else if (customType.getScope() == DocumentScope.MANUFACTURER) {
            // 마스터 품목이 1개 이상 연결되어 있는 활성 제조사만 조회
            List<Long> activeManufacturerIds = productRepository.findActiveManufacturerIdsWithMasterProducts();
            List<DocumentRequirement> toSave = new ArrayList<>();
            for (Long mId : activeManufacturerIds) {
                Optional<DocumentRequirement> existing = requirementRepository
                        .findByManufacturerIdAndCustomDocumentTypeId(mId, customType.getId());
                if (existing.isEmpty()) {
                    toSave.add(DocumentRequirement.builder()
                            .manufacturerId(mId)
                            .customDocumentTypeId(customType.getId())
                            .status(DocumentStatus.PENDING)
                            .build());
                }
            }
            if (!toSave.isEmpty()) {
                requirementRepository.saveAll(toSave);
            }
        }
    }

    /**
     * [스케줄러 경량화] 엔티티 재조회 없이 Projection 데이터만으로 이메일 발송 및 토큰 갱신을 수행합니다.
     *
     * @param target       서류 요청 대상 Projection
     * @param emailAddress 수신자 이메일 주소
     * @throws IllegalArgumentException 요청 정보나 이메일이 유효하지 않은 경우
     * @throws IllegalStateException    마스터 제품이 아닌 품목에 요청한 경우
     */
    @Transactional
    public void sendEmailRequest(DocumentRequirementRepository.ScheduledDocumentTargetProjection target, String emailAddress) {
        if (target == null || emailAddress == null || emailAddress.trim().isEmpty()) {
            throw new IllegalArgumentException("요청 정보 또는 수신처 이메일이 올바르지 않습니다.");
        }

        if (target.getProductId() != null && !Boolean.TRUE.equals(target.getProductIsMaster())) {
            throw new IllegalStateException("정합성 위반: 마스터 제품(isMaster=true)에 대해서만 서류를 요청할 수 있습니다.");
        }

        String docName = resolveDocumentName(target.getDocumentEnumType(), target.getCustomDocumentTypeId(), target.getCustomDocumentName());
        String targetName = target.getProductName() != null ? target.getProductName()
                : (target.getManufacturerName() != null ? target.getManufacturerName() : "미지정 대상");

        String token = UUID.randomUUID().toString();
        LocalDateTime expiresAt = LocalDateTime.now().plusDays(14);
        dispatchSingleRequestEmail(target.getId(), docName, targetName, emailAddress, token, expiresAt);
        requirementRepository.updateRequestTokenAndStatus(target.getId(), DocumentStatus.REQUESTED, token, expiresAt);
    }

    /**
     * 필수 서류 요구사항에 맞게 벤더에 이메일 요청을 발송하고 로그(토큰)를 기록합니다.
     *
     * @param req          서류 요구조건 엔티티
     * @param emailAddress 수신자 이메일 주소
     * @throws Exception 이메일 발송 또는 유효성 검증 실패 시
     */
    @Transactional
    public void sendEmailRequest(DocumentRequirement req, String emailAddress) throws Exception {
        if (req == null || emailAddress == null || emailAddress.trim().isEmpty()) {
            throw new IllegalArgumentException("요청 정보 또는 수신처 이메일이 올바르지 않습니다.");
        }

        // 비즈니스 정합성 2차 방어선: scope=PRODUCT인 경우 product.isMaster = true 여부 검증
        if (req.getProductId() != null) {
            Product prod = productRepository.findById(req.getProductId())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 품목입니다."));
            if (!prod.isMaster()) {
                throw new IllegalStateException("정합성 위반: 마스터 제품(isMaster=true)에 대해서만 서류를 요청할 수 있습니다.");
            }
        }

        String docName = getDocumentName(req);
        String targetName = getTargetName(req);

        String token = UUID.randomUUID().toString();
        LocalDateTime expiresAt = LocalDateTime.now().plusDays(14);
        dispatchSingleRequestEmail(req.getId(), docName, targetName, emailAddress, token, expiresAt);

        // 3. 요구사항 상태 및 보안 토큰 변경
        req.setStatus(DocumentStatus.REQUESTED);
        req.setSecurityToken(token);
        req.setTokenExpiresAt(expiresAt);
        requirementRepository.save(req);
    }

    /**
     * 단건 서류 요청 로그를 저장하고 비동기 이메일 발송 및 감사 로그 기록을 수행합니다.
     *
     * @param requirementId 서류 요구조건 ID
     * @param docName       서류명
     * @param targetName    대상 품목/제조사명
     * @param emailAddress  수신자 이메일
     * @param token         발급된 일회성 업로드 토큰
     * @param expiresAt     토큰 만료 일시
     */
    private void dispatchSingleRequestEmail(Long requirementId, String docName, String targetName,
                                            String emailAddress, String token, LocalDateTime expiresAt) {
        DocumentRequestLog logEntity = DocumentRequestLog.builder()
                .requirementId(requirementId)
                .requestedAt(LocalDateTime.now())
                .uploadToken(token)
                .tokenExpiresAt(expiresAt)
                .emailSentTo(emailAddress)
                .reminderCount(0)
                .build();
        requestLogRepository.save(logEntity);

        // 2. 이메일 템플릿 본문 작성 (한국어/영어 병기)
        String uploadLink = frontendUrl + "/vendor/upload?token=" + token;
        String subject = "[QMS 필수서류 제출 요청 / Document Request] " + targetName + " - " + docName;
        String body = "<html>" +
                "<body style=\"font-family: Arial, sans-serif; line-height: 1.6; color: #333;\">" +
                "  <h2>QMS 필수 품질서류 자동 요청 안내 <br/><span style=\"font-size: 14px; color: #666; font-weight: normal;\">Notice of Required Quality Document Submission</span></h2>" +
                "  <hr style=\"border: none; border-top: 1px solid #eee; margin: 15px 0;\"/>" +
                "  <p>안녕하세요. <b>" + targetName + "</b> 관련 품질서류 보완 및 제출을 요청드립니다.<br/>" +
                "  <span style=\"font-size: 12px; color: #555;\">Dear Vendor, please submit the required quality document for <b>" + targetName + "</b>.</span></p>" +
                "  <p>제출 대상 서류 (Document): <b>" + docName + "</b></p>" +
                "  <p>아래 안전 링크를 클릭하여 별도의 회원가입/로그인 없이 파일(PDF, DOCX, 이미지)을 직접 제출하실 수 있습니다.<br/>" +
                "  <span style=\"font-size: 12px; color: #555;\">Please click the secure link below to upload your document directly without login.</span></p>" +
                "  <p style=\"margin: 20px 0;\"><a href=\"" + uploadLink + "\" style=\"display: inline-block; padding: 12px 24px; color: white; background-color: #2563eb; text-decoration: none; border-radius: 6px; font-weight: bold;\">📂 품질 서류 제출하러 가기 (Submit Document)</a></p>" +
                "  <p style=\"font-size: 12px; color: #666;\">링크가 클릭되지 않는 경우 아래 주소를 복사하여 브라우저에 붙여넣어 주세요.<br/>If the button doesn't work, copy and paste the URL below into your browser:</p>" +
                "  <p style=\"font-size: 12px; color: #2563eb;\">" + uploadLink + "</p>" +
                "  <p style=\"font-size: 12px; color: #dc2626;\">※ 본 링크는 발송일로부터 14일 동안 유효하며 1회 제출 시 파기됩니다. (만료일: " + expiresAt.toString().substring(0, 16).replace("T", " ") + ")<br/>" +
                "  * This link is valid for 14 days and will expire after a successful submission.</p>" +
                "</body>" +
                "</html>";

        // EmailService의 공용 비동기 발송 활용
        for (String address : RecipientGuard.split(List.of(emailAddress))) {
            emailService.sendSecretEmailAsync(address, subject, body);
        }

        try {
            auditLogService.logAction(
                    "SYSTEM_MAIL",
                    "DOCUMENT_REQUEST_EMAIL",
                    "필수 품질서류 발송/독촉 이메일",
                    String.format("서류 ID [%d] 제출 요청 이메일 발송 완료 (수신: %s)", requirementId, emailAddress)
            );
        } catch (Exception e) {
            log.error("Failed to log audit for document request email", e);
        }
    }

    /** 화면에서 요청한 발송의 수신자 확인. 서류마다 그 제조사 기준으로 판정한다. */
    @Transactional
    public void requireRecipient(List<Long> requirementIds, String emailAddress) {
        if (requirementIds == null || emailAddress == null) return;
        recipientGuard.require(requirementRepository.findAllById(requirementIds).stream()
                .map(this::manufacturerNameOf)
                .distinct()
                .map(name -> RecipientGuard.Target.of(name, emailAddress))
                .toList(), "DOCUMENT_REQUEST", requirementIds.size() == 1 ? requirementIds.get(0) : null);
    }

    /** 서류 요구조건의 대상 제조사명. 정해지지 않았으면 빈 문자열. */
    @Transactional(readOnly = true)
    public String manufacturerNameOf(DocumentRequirement req) {
        String name = null;
        if (req.getManufacturerId() != null) {
            name = manufacturerRepository.findById(req.getManufacturerId()).map(m -> m.getName()).orElse(null);
        } else if (req.getProductId() != null) {
            name = productRepository.findById(req.getProductId())
                    .map(p -> p.getManufacturerInfo() != null ? p.getManufacturerInfo().getName() : p.getManufacturer())
                    .orElse(null);
        }
        return name == null ? "" : name;
    }

    /**
     * 마스터 품목에 연동된 복수의 선택 서류들을 단일 통합 토큰 및 한 번의 이메일 전송으로 일괄 발송 처리합니다.
     *
     * @param requirementIds 일괄 요청할 서류 요구조건 ID 목록
     * @param emailAddress   수신자 이메일 주소
     * @return 발송 처리된 서류 요구조건 건수
     */
    @Transactional
    public int sendBatchDocumentRequests(List<Long> requirementIds, String emailAddress) {
        if (requirementIds == null || requirementIds.isEmpty()) {
            return 0;
        }

        List<DocumentRequirement> reqs = requirementRepository.findAllById(requirementIds);
        if (reqs.isEmpty()) return 0;

        StringBuilder docNamesBuilder = new StringBuilder();
        String targetName = getTargetName(reqs.get(0));

        String token = UUID.randomUUID().toString();
        LocalDateTime expiresAt = LocalDateTime.now().plusDays(14);

        List<DocumentRequestLog> logEntities = new ArrayList<>();
        for (int i = 0; i < reqs.size(); i++) {
            DocumentRequirement req = reqs.get(i);
            String docName = getDocumentName(req);
            docNamesBuilder.append(docName);
            if (i < reqs.size() - 1) docNamesBuilder.append(", ");

            DocumentRequestLog logEntity = DocumentRequestLog.builder()
                    .requirementId(req.getId())
                    .requestedAt(LocalDateTime.now())
                    .uploadToken(token)
                    .tokenExpiresAt(expiresAt)
                    .emailSentTo(emailAddress)
                    .reminderCount(0)
                    .build();
            logEntities.add(logEntity);

            req.setStatus(DocumentStatus.REQUESTED);
            req.setSecurityToken(token);
            req.setTokenExpiresAt(expiresAt);
        }
        requestLogRepository.saveAll(logEntities);
        requirementRepository.saveAll(reqs);

        String allDocNames = docNamesBuilder.toString();
        String uploadLink = frontendUrl + "/vendor/upload?token=" + token;
        String subject = "[QMS 필수서류 제출 요청 / Document Request] " + (targetName != null ? targetName : "마스터 품목") + " - " + allDocNames;
        String body = "<html>" +
                "<body style=\"font-family: Arial, sans-serif; line-height: 1.6; color: #333;\">" +
                "  <h2>QMS 필수 품질서류 일괄 요청 안내 <br/><span style=\"font-size: 14px; color: #666; font-weight: normal;\">Notice of Required Quality Documents Submission</span></h2>" +
                "  <hr style=\"border: none; border-top: 1px solid #eee; margin: 15px 0;\"/>" +
                "  <p>안녕하세요. <b>" + targetName + "</b> 관련 필수 품질서류 보완 및 제출을 요청드립니다.<br/>" +
                "  <span style=\"font-size: 12px; color: #555;\">Dear Vendor, please submit the required quality documents for <b>" + targetName + "</b>.</span></p>" +
                "  <p>제출 대상 서류 목록 (Selected Documents): <b>" + allDocNames + "</b></p>" +
                "  <p>아래 안전 링크를 클릭하여 별도의 회원가입/로그인 없이 파일(PDF, DOCX, 이미지)을 직접 제출하실 수 있습니다.<br/>" +
                "  <span style=\"font-size: 12px; color: #555;\">Please click the secure link below to upload your documents directly without login.</span></p>" +
                "  <p style=\"margin: 20px 0;\"><a href=\"" + uploadLink + "\" style=\"display: inline-block; padding: 12px 24px; color: white; background-color: #2563eb; text-decoration: none; border-radius: 6px; font-weight: bold;\">📂 선택 서류 제출하러 가기 (Submit Selected Documents)</a></p>" +
                "  <p style=\"font-size: 12px; color: #666;\">링크가 클릭되지 않는 경우 아래 주소를 복사하여 브라우저에 붙여넣어 주세요.<br/>If the button doesn't work, copy and paste the URL below into your browser:</p>" +
                "  <p style=\"font-size: 12px; color: #2563eb;\">" + uploadLink + "</p>" +
                "  <p style=\"font-size: 12px; color: #dc2626;\">※ 본 링크는 발송일로부터 14일 동안 유효하며 1회 제출 시 파기됩니다. (만료일: " + expiresAt.toString().substring(0, 16).replace("T", " ") + ")<br/>" +
                "  * This link is valid for 14 days and will expire after a successful submission.</p>" +
                "</body>" +
                "</html>";

        for (String address : RecipientGuard.split(List.of(emailAddress))) {
            emailService.sendSecretEmailAsync(address, subject, body);
        }
        return reqs.size();
    }

    /**
     * 벤더 업로드용 1회성 토큰의 존재 여부, 기사용 여부 및 만료 시간을 검증합니다.
     *
     * @param token 검증할 업로드 토큰
     * @return 유효한 서류 요청 로그 엔티티
     * @throws IllegalArgumentException 존재하지 않는 토큰인 경우
     * @throws IllegalStateException    이미 사용되었거나 만료된 토큰인 경우
     */
    @Transactional(readOnly = true)
    public DocumentRequestLog verifyUploadToken(String token) {
        DocumentRequestLog logEntity = requestLogRepository.findByUploadToken(token)
                .orElseThrow(() -> new IllegalArgumentException("요효하지 않은 링크이거나 존재하지 않는 토큰입니다."));

        if (logEntity.getUploadedAt() != null) {
            throw new IllegalStateException("이미 서류 업로드가 완료된 1회성 만료 링크입니다.");
        }

        if (logEntity.getTokenExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("해당 제출 링크가 만료되었습니다. 담당자에게 재발송을 요청해 주십시오.");
        }

        return logEntity;
    }

    /**
     * 제조사 셀프 업로드 제출 완료 후 로그 기록, 요구조건 상태(FULFILLED) 전환 및 차기 제출 예정일을 계산합니다.
     *
     * @param token           업로드 보안 토큰
     * @param uploadedFileUrl 업로드된 파일 URL
     * @throws IllegalStateException 연동된 서류 요구조건을 찾을 수 없거나 토큰이 유효하지 않은 경우
     */
    @Transactional
    public void fulfillDocumentRequest(String token, String uploadedFileUrl) {
        // 1. 토큰 유효성 2차 방어선 검증
        DocumentRequestLog logEntity = verifyUploadToken(token);

        // 2. 제출 정보 기록
        logEntity.setUploadedAt(LocalDateTime.now());
        logEntity.setUploadedFileUrl(uploadedFileUrl);
        requestLogRepository.save(logEntity);

        // 3. 요구사항 갱신 및 주기 연산
        DocumentRequirement req = requirementRepository.findById(logEntity.getRequirementId())
                .orElseThrow(() -> new IllegalStateException("연동된 필수 서류 정보를 찾을 수 없습니다."));

        req.setStatus(DocumentStatus.FULFILLED);
        req.setLastReceivedDate(LocalDate.now());

        // 주기 계산 분기
        RecurrenceType recType = getRecurrenceType(req);
        if (recType == RecurrenceType.ONE_TIME) {
            req.setNextDueDate(null); // 최초 1회만 제출하는 항목이므로 완료 후 스케줄러에서 영구 제외
        } else {
            int periodMonths = getPeriodMonths(req);
            req.setNextDueDate(LocalDate.now().plusMonths(periodMonths));
        }

        requirementRepository.save(req);
        log.info("[DOCUMENT] Fulfill requirement successfully: id={}, status=FULFILLED, nextDueDate={}", req.getId(), req.getNextDueDate());
    }

    // --- 헬퍼 유틸리티 메서드 ---

    /**
     * 서류 요구조건 엔티티에서 표시용 서류명을 추출합니다.
     *
     * @param req 서류 요구조건 엔티티
     * @return 한글 서류명
     */
    public String getDocumentName(DocumentRequirement req) {
        String customName = (req.getCustomDocumentType() != null) ? req.getCustomDocumentType().getName() : null;
        return resolveDocumentName(req.getDocumentEnumType(), req.getCustomDocumentTypeId(), customName);
    }

    private String resolveDocumentName(DocumentEnumType enumType, Long customTypeId, String customName) {
        if (enumType != null) {
            switch (enumType) {
                case MSDS: return "MSDS (물질안전보건자료)";
                case MANUFACTURING_PROCESS_CHART: return "제조공정도";
                case PRODUCT_STANDARD: return "제품표준서";
                case STABILITY_TEST: return "안정성테스트보고서";
            }
        } else if (customTypeId != null && customName != null) {
            return customName;
        }
        return "미지정 서류";
    }

    private String getTargetName(DocumentRequirement req) {
        if (req.getProduct() != null) {
            return req.getProduct().getProductName();
        } else if (req.getManufacturer() != null) {
            return req.getManufacturer().getName();
        }
        return "미지정 대상";
    }

    private RecurrenceType getRecurrenceType(DocumentRequirement req) {
        if (req.getDocumentEnumType() != null) {
            return req.getDocumentEnumType().getRecurrenceType();
        } else if (req.getCustomDocumentType() != null) {
            return RecurrenceType.valueOf(req.getCustomDocumentType().getRecurrenceType());
        }
        return RecurrenceType.ONE_TIME;
    }

    private int getPeriodMonths(DocumentRequirement req) {
        if (req.getDocumentEnumType() != null) {
            return req.getDocumentEnumType().getPeriodMonths();
        } else if (req.getCustomDocumentType() != null) {
            return req.getCustomDocumentType().getPeriodMonths();
        }
        return 12;
    }
}
