package com.example.ims.controller;

import com.example.ims.service.ManufacturerScope;
import com.example.ims.entity.*;
import com.example.ims.repository.CustomDocumentTypeRepository;
import com.example.ims.repository.DocumentRequirementRepository;
import com.example.ims.repository.DocumentRequirementSpecification;
import com.example.ims.service.DocumentRequestService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;

/**
 * [기능 정의] 협력 제조사의 사업자등록증·ISO인증서·성적서 등 필수 품질서류 요청 및 제출 현황을 관리합니다.
 * [주요 역할] 제조사별 서류 매트릭스 조회, 추가서류 유형 설정, 독촉 메일/토큰 발급 및 이력 조회
 * [접근 권한/격리 정책] 사내 품질/관리자 전체 조회 및 독촉 발송, ROLE_MANUFACTURER는 자사 서류만 조회·제출
 * [연관 서비스/화면] DocumentRequestService, DocumentRequirementRepository / DocumentRequestManagementPage.jsx, DocumentCycleConfigPage.jsx
 */
@Tag(name = "03-협력사 필수 품질서류 관리", description = "제조사별 필수/추가 품질서류 주기 관리, 만료 추적 및 자동 독촉 API")
@RestController
@RequestMapping("/api/document-requests")
@RequiredArgsConstructor
public class DocumentRequestManagementController {

    private static final Logger log = LoggerFactory.getLogger(DocumentRequestManagementController.class);

    private final DocumentRequirementRepository requirementRepository;
    private final CustomDocumentTypeRepository customDocumentTypeRepository;
    private final DocumentRequestService requestService;
    private final com.example.ims.service.FileStorageService fileStorageService;
    private final com.example.ims.service.AuditLogService auditLogService;
    private final com.example.ims.repository.UserRepository userRepository;
    private final com.example.ims.repository.SystemSettingRepository settingRepository;
    private final com.example.ims.repository.DocumentRequirementHistoryRepository historyRepository;
    private final com.example.ims.repository.ProductRepository productRepository;
    private final com.example.ims.repository.ManufacturerRepository manufacturerRepository;

    /**
     * 필터 조건 및 페이징 처리를 지원하는 품질 서류 요구사항 리스트 조회 API
     */
    @Operation(summary = "협력사 필수 품질서류 관리 목록/상세 조회 (getDocumentRequirements)", description = "협력사 필수 품질서류 관리 GET 엔드포인트(/) - 권한: @perm.can('documentRequests', 'VIEW') or @perm.isManufacturer()")
    @GetMapping
    @PreAuthorize("@perm.can('documentRequests', 'VIEW') or @perm.isManufacturer()")
    public ResponseEntity<?> getDocumentRequirements(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String manufacturer,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String itemCode,
            @RequestParam(required = false) String productName,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails
    ) {
        Long manufacturerId = null;
        if (userDetails != null) {
            com.example.ims.entity.User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
            if (user != null && ManufacturerScope.isManufacturer(user)) {
                if (user.getManufacturer() != null) {
                    manufacturerId = user.getManufacturer().getId();
                } else if (user.getCompanyName() != null && !user.getCompanyName().trim().isEmpty()) {
                    manufacturerId = manufacturerRepository.findByName(user.getCompanyName().trim()).map(Manufacturer::getId).orElse(null);
                }
                if (manufacturerId == null) {
                    manufacturerId = -1L;
                }
            }
        }

        Specification<DocumentRequirement> spec = DocumentRequirementSpecification.filterBy(
                search, manufacturer, status, scope, startDate, endDate, itemCode, productName, manufacturerId
        );
        
        Sort sort = Sort.by(
            Sort.Order.desc("status"),
            Sort.Order.asc("nextDueDate")
        );
        
        PageRequest pageRequest = PageRequest.of(page, size, sort);
        Page<DocumentRequirement> result = requirementRepository.findAll(spec, pageRequest);
        
        return ResponseEntity.ok(result);
    }

    /**
     * 특정 수동 요구 서류 건에 대해 이메일 즉시 재발송 (Audit Log 기록)
     */
    @Operation(summary = "협력사 필수 품질서류 관리 등록/처리 (reRequestDocument)", description = "협력사 필수 품질서류 관리 POST 엔드포인트(/{requirementId}/re-request) - 권한: hasAnyRole('ADMIN', 'QUALITY')")
    @PostMapping("/{requirementId}/re-request")
    @PreAuthorize("@perm.can('documentRequests', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> reRequestDocument(
            @PathVariable Long requirementId,
            @RequestBody ReRequestPayload payload,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails
    ) {
        requestService.requireRecipient(List.of(requirementId), payload.getRecipientEmail());
        try {
            DocumentRequirement req = requirementRepository.findById(requirementId)
                    .orElseThrow(() -> new IllegalArgumentException("요청 대상을 찾을 수 없습니다."));
            
            requestService.sendEmailRequest(req, payload.getRecipientEmail());

            String username = (userDetails != null) ? userDetails.getUsername() : "SYSTEM";
            try {
                auditLogService.logAction(
                    username,
                    "DOCUMENT_RE_REQUEST",
                    "서류 요구사항 재발송",
                    String.format("서류 ID [%d] 수신처 [%s]로 재발송 완료", requirementId, payload.getRecipientEmail())
                );
            } catch (Exception auditEx) {
                log.error("Failed to log audit for document re-request", auditEx);
            }

            return ResponseEntity.ok().body("{\"message\": \"성공적으로 이메일 요청을 발송하였습니다.\"}");
        } catch (Exception e) {
            log.error("Failed to manual re-request document: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body("{\"error\": \"재발송 실패\", \"message\": \"" + e.getMessage() + "\"}");
        }
    }

    /**
     * 개별 서류 요구조건의 제출기한(nextDueDate) 수동 지정/수정 API
     */
    @Operation(summary = "협력사 필수 품질서류 관리 수정/상태 전이 (updateDueDate)", description = "협력사 필수 품질서류 관리 PUT 엔드포인트(/{id}/due-date) - 권한: hasAnyRole('ADMIN', 'QUALITY')")
    @PutMapping("/{id}/due-date")
    @PreAuthorize("@perm.can('documentRequests', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> updateDueDate(
            @PathVariable Long id,
            @RequestBody UpdateDueDatePayload payload
    ) {
        DocumentRequirement req = requirementRepository.findById(id).orElse(null);
        if (req == null) {
            return ResponseEntity.notFound().build();
        }
        if (payload.getDueDate() != null && !payload.getDueDate().trim().isEmpty()) {
            req.setNextDueDate(java.time.LocalDate.parse(payload.getDueDate().trim()));
        } else {
            req.setNextDueDate(null);
        }
        requirementRepository.save(req);
        return ResponseEntity.ok().body("{\"message\": \"제출 기한이 성공적으로 업데이트되었습니다.\"}");
    }

    @Data
    public static class UpdateDueDatePayload {
        private String dueDate;
    }

    /**
     * 선택된 복수의 필수 서류 항목들에 대해 일괄 이메일 재발송 (Audit Log 기록)
     */
    @Operation(summary = "협력사 필수 품질서류 관리 등록/처리 (batchReRequestDocuments)", description = "협력사 필수 품질서류 관리 POST 엔드포인트(/batch-re-request) - 권한: hasAnyRole('ADMIN', 'QUALITY')")
    @PostMapping("/batch-re-request")
    @PreAuthorize("@perm.can('documentRequests', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> batchReRequestDocuments(
            @RequestBody BatchReRequestPayload payload,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails
    ) {
        requestService.requireRecipient(payload.getRequirementIds(), payload.getRecipientEmail());
        try {
            int sentCount = requestService.sendBatchDocumentRequests(payload.getRequirementIds(), payload.getRecipientEmail());

            String username = (userDetails != null) ? userDetails.getUsername() : "SYSTEM";
            try {
                auditLogService.logAction(
                    username,
                    "DOCUMENT_BATCH_RE_REQUEST",
                    "서류 요구사항 일괄 선택 재발송",
                    String.format("서류 [%d]건 수신처 [%s]로 일괄 재발송 완료", sentCount, payload.getRecipientEmail())
                );
            } catch (Exception auditEx) {
                log.error("Failed to log audit for document batch re-request", auditEx);
            }

            return ResponseEntity.ok().body("{\"message\": \"성공적으로 " + sentCount + "건의 선택 서류 재발송 요청을 발송하였습니다.\", \"sentCount\": " + sentCount + "}");
        } catch (Exception e) {
            log.error("Failed to batch re-request documents: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body("{\"error\": \"일괄 재발송 실패\", \"message\": \"" + e.getMessage() + "\"}");
        }
    }

    @Data
    public static class BatchReRequestPayload {
        private List<Long> requirementIds;
        private String recipientEmail;
    }

    /**
     * 서류 종류별 자동 발송/갱신 주기 및 D-Day 설정 조회 API
     */
    @Operation(summary = "협력사 필수 품질서류 관리 목록/상세 조회 (getCycleConfigs)", description = "협력사 필수 품질서류 관리 GET 엔드포인트(/cycle-configs) - 권한: SecurityConfig 전역 인증/인가 정책 적용")
    @GetMapping("/cycle-configs")
    public ResponseEntity<?> getCycleConfigs() {
        com.example.ims.entity.SystemSetting setting = settingRepository.findById("DOCUMENT_CYCLE_CONFIGS").orElse(null);
        if (setting == null) {
            String defaultConfig = "{" +
                    "\"MSDS\":{\"periodMonths\":12,\"reminderDDay\":14}," +
                    "\"MANUFACTURING_PROCESS_CHART\":{\"periodMonths\":0,\"reminderDDay\":14}," +
                    "\"PRODUCT_STANDARD\":{\"periodMonths\":0,\"reminderDDay\":14}," +
                    "\"STABILITY_TEST\":{\"periodMonths\":0,\"reminderDDay\":14}," +
                    "\"COA\":{\"periodMonths\":1,\"reminderDDay\":7}" +
                    "}";
            return ResponseEntity.ok(defaultConfig);
        }
        return ResponseEntity.ok(setting.getSettingValue());
    }

    /**
     * 서류 종류별 자동 발송/갱신 주기 및 D-Day 설정 저장 API
     */
    @Operation(summary = "협력사 필수 품질서류 관리 신규 등록/제출 (saveCycleConfigs)", description = "협력사 필수 품질서류 관리 POST 엔드포인트(/cycle-configs) - 권한: hasAnyRole('ADMIN', 'QUALITY')")
    @PostMapping("/cycle-configs")
    @PreAuthorize("@perm.can('documentRequests', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> saveCycleConfigs(@RequestBody String configJson) {
        com.example.ims.entity.SystemSetting setting = settingRepository.findById("DOCUMENT_CYCLE_CONFIGS")
                .orElse(com.example.ims.entity.SystemSetting.builder()
                        .settingKey("DOCUMENT_CYCLE_CONFIGS")
                        .description("서류 종류별 자동 발송/갱신 주기 및 D-Day 알림 설정")
                        .build());
        setting.setSettingValue(configJson);
        setting.setUpdatedAt(java.time.LocalDateTime.now());
        settingRepository.save(setting);
        return ResponseEntity.ok().body("{\"message\": \"서류 갱신 주기 설정이 성공적으로 저장되었습니다.\"}");
    }

    /**
     * 관리자용 기존 DB 전체 마스터 품목 서류 요구조건 수동 1회 일괄 동기화/생성 API
     */
    @Operation(summary = "협력사 필수 품질서류 관리 목록/상세 조회 (syncAllMasters)", description = "협력사 필수 품질서류 관리 POST 엔드포인트(/sync-masters) - 권한: hasAnyRole('ADMIN', 'QUALITY')")
    @PostMapping("/sync-masters")
    @PreAuthorize("@perm.can('documentRequests', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> syncAllMasters() {
        int syncedCount = requestService.syncAllMasterProductRequirements();
        return ResponseEntity.ok().body("{\"message\": \"성공적으로 " + syncedCount + "개 마스터 품목의 필수 서류 요구사항이 동기화 생성되었습니다.\", \"syncedCount\": " + syncedCount + "}");
    }

    /**
     * [보안 감사 & 격리 검증] 제조사 보안 링크 전용 정보 조회 API
     * 외부 제조사는 QMS 내부 계정이 없으므로 permitAll()로 열려 있으나,
     * 오직 고유 암호화 보안 토큰(UUID securityToken) 검증에 성공한 서류 요구사항에 한해서만 데이터가 엄격히 격리 반환됩니다.
     */
    @Operation(summary = "협력사 필수 품질서류 관리 목록/상세 조회 (getVendorPortalData)", description = "협력사 필수 품질서류 관리 GET 엔드포인트(/vendor-portal) - 권한: permitAll()")
    @GetMapping("/vendor-portal")
    @PreAuthorize("permitAll()")
    public ResponseEntity<?> getVendorPortalData(@RequestParam String token) {
        if (token == null || token.trim().isEmpty()) {
            return ResponseEntity.badRequest().body("{\"message\": \"보안 토큰이 유효하지 않습니다.\"}");
        }

        DocumentRequirement req = requirementRepository.findBySecurityToken(token.trim()).orElse(null);
        if (req == null) {
            return ResponseEntity.status(404).body("{\"message\": \"해당 보안 토큰과 연결된 서류 요구사항을 찾을 수 없습니다.\"}");
        }
        if (req.getTokenExpiresAt() != null && java.time.LocalDateTime.now().isAfter(req.getTokenExpiresAt())) {
            return ResponseEntity.status(410).body("{\"message\": \"만료된 보안 링크입니다. 품질 담당자에게 링크 재발송을 요청해주세요.\"}");
        }

        Product product = null;
        if (req.getProductId() != null) {
            product = productRepository.findById(req.getProductId()).orElse(null);
        }

        List<Product> childProducts = List.of();
        if (product != null && product.getItemCode() != null) {
            final String parentCode = product.getItemCode();
            // [성능 최적화] 전체 제품(findAll) 메모리 로드 및 스트림 필터링을 제거하고 DB 레벨 인덱스 조건 검색 수행
            // 요청 서류의 제조사와 같은 제조사 품목만 담는다. 제조사를 알 수 없으면 담지 않는다.
            Long requestedId = req.getManufacturerId() != null ? req.getManufacturerId()
                    : product.getManufacturerInfo() != null ? product.getManufacturerInfo().getId() : null;
            String requestedName = req.getManufacturerId() != null
                    ? manufacturerRepository.findById(req.getManufacturerId()).map(com.example.ims.entity.Manufacturer::getName).orElse(null)
                    : product.getManufacturerInfo() != null ? product.getManufacturerInfo().getName() : product.getManufacturer();
            childProducts = productRepository.findByParentItemCode(parentCode).stream()
                    .filter(child -> requestedId != null && child.getManufacturerInfo() != null
                            ? requestedId.equals(child.getManufacturerInfo().getId())
                            : com.example.ims.service.ManufacturerScope.sameCompany(requestedName,
                                    child.getManufacturerInfo() != null ? child.getManufacturerInfo().getName() : child.getManufacturer()))
                    .toList();
        }

        var histories = historyRepository.findByRequirementIdOrderByUploadedAtDesc(req.getId());

        return ResponseEntity.ok(java.util.Map.of(
                "requirement", req,
                "product", product != null ? product : java.util.Collections.emptyMap(),
                "childProducts", childProducts,
                "histories", histories
        ));
    }

    /**
     * [보안 감사 & 무결성 검증] 제조사 보안 포털 서류 (PDF / 이미지) 업로드 및 변경 이력 기록 API
     * 외부 제조사의 비인가 접근을 차단하기 위해 유효한 securityToken 일치 여부를 필수 검증합니다.
     */
    @Operation(summary = "협력사 필수 품질서류 관리 파일 업로드/서빙 (uploadVendorDocument)", description = "협력사 필수 품질서류 관리 POST 엔드포인트(/vendor-upload) - 권한: permitAll()")
    @PostMapping(value = "/vendor-upload", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("permitAll()")
    public ResponseEntity<?> uploadVendorDocument(
            @RequestParam("token") String token,
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            @RequestParam(required = false) String uploaderName,
            @RequestParam(required = false) String changeReason) {
        if (token.trim().isEmpty()) {
            return ResponseEntity.badRequest().body("{\"message\": \"보안 토큰이 필요합니다.\"}");
        }

        DocumentRequirement req = requirementRepository.findBySecurityToken(token.trim()).orElse(null);
        if (req == null) {
            return ResponseEntity.status(404).body("{\"message\": \"유효하지 않은 보안 토큰입니다.\"}");
        }
        if (req.getTokenExpiresAt() != null && java.time.LocalDateTime.now().isAfter(req.getTokenExpiresAt())) {
            return ResponseEntity.status(410).body("{\"message\": \"만료된 보안 링크입니다. 서류를 제출할 수 없습니다.\"}");
        }

        // 파일 주소와 이름은 이 요청으로 저장한 파일에서만 정한다.
        String storedName = fileStorageService.storeFile(file);
        assignOwner(storedName, req);
        String fileUrl = "/uploads/" + storedName;
        String fileName = fileStorageService.originalFileName(fileUrl).orElse(storedName);
        String uploader = uploaderName != null && !uploaderName.isBlank() ? uploaderName.trim() : "제조사 담당자";

        req.setStatus(DocumentStatus.FULFILLED);
        req.setLastReceivedDate(LocalDate.now());
        req.setLastUploadedBy(uploader);
        req.setLastUploadedAt(java.time.LocalDateTime.now());
        requirementRepository.save(req);

        // 이력 기록 저장
        DocumentRequirementHistory history = DocumentRequirementHistory.builder()
                .requirementId(req.getId())
                .fileName(fileName)
                .fileUrl(fileUrl)
                .uploadedBy(uploader)
                .uploadedAt(java.time.LocalDateTime.now())
                .changeReason(changeReason != null ? changeReason.trim() : "서류 업로드/갱신 제출")
                .status(DocumentStatus.FULFILLED)
                .build();
        historyRepository.save(history);

        // 감사 로그 기록
        try {
            auditLogService.logAction(
                    uploader,
                    "VENDOR_DOCUMENT_UPLOAD",
                    "제조사 품질서류 제출",
                    String.format("서류 ID [%d] 파일명 [%s] 제출 완료", req.getId(), fileName)
            );
        } catch (Exception e) {
            log.error("Failed to log audit for vendor upload", e);
        }

        return ResponseEntity.ok().body("{\"message\": \"성공적으로 서류가 업로드 및 제출 완료되었습니다.\"}");
    }

    /**
     * 개별 요구서류 변경 이력 타임라인 조회 API
     */
    @Operation(summary = "협력사 필수 품질서류 관리 목록/상세 조회 (getRequirementHistories)", description = "협력사 필수 품질서류 관리 GET 엔드포인트(/{id}/histories) - 권한: @perm.can('documentRequests', 'VIEW') or @perm.isManufacturer()")
    @GetMapping("/{id}/histories")
    @PreAuthorize("@perm.can('documentRequests', 'VIEW') or @perm.isManufacturer()")
    public ResponseEntity<?> getRequirementHistories(
            @PathVariable Long id,
            @org.springframework.security.core.annotation.AuthenticationPrincipal org.springframework.security.core.userdetails.UserDetails userDetails) {
        if (userDetails != null) {
            com.example.ims.entity.User user = userRepository.findByUsername(userDetails.getUsername()).orElse(null);
            if (user != null && ManufacturerScope.isManufacturer(user)) {
                DocumentRequirement req = requirementRepository.findById(id).orElse(null);
                if (req == null) {
                    return ResponseEntity.notFound().build();
                }
                Long userMfrId = user.getManufacturer() != null ? user.getManufacturer().getId() : null;
                if (userMfrId == null && user.getCompanyName() != null && !user.getCompanyName().trim().isEmpty()) {
                    userMfrId = manufacturerRepository.findByName(user.getCompanyName().trim()).map(Manufacturer::getId).orElse(null);
                }
                Long reqMfrId = req.getManufacturer() != null ? req.getManufacturer().getId() : null;
                if (userMfrId == null || reqMfrId == null || !userMfrId.equals(reqMfrId)) {
                    log.warn("[SECURITY] Manufacturer {} attempted to access histories of requirement {} owned by manufacturer {}",
                            user.getUsername(), id, reqMfrId);
                    return ResponseEntity.notFound().build();
                }
            }
        }
        List<DocumentRequirementHistory> histories = historyRepository.findByRequirementIdOrderByUploadedAtDesc(id);
        return ResponseEntity.ok(histories);
    }

    /** 올린 파일의 소유자를 서류의 대상 제조사로 기록해 그 제조사 계정이 열람할 수 있게 한다. */
    private void assignOwner(String storedName, DocumentRequirement req) {
        Long ownerId = req.getManufacturerId();
        if (ownerId == null && req.getProductId() != null) {
            ownerId = productRepository.findById(req.getProductId())
                    .map(p -> p.getManufacturerInfo() != null ? p.getManufacturerInfo().getId() : null)
                    .orElse(null);
        }
        if (ownerId == null) return;
        Long owner = ownerId;
        var files = fileStorageService.getStoredFileRepository();
        files.findById(storedName).ifPresent(stored -> {
            stored.setManufacturerId(owner);
            files.save(stored);
        });
    }
    /**
     * 협력사 필수 품질서류 관리 목록/상세 조회 (getCustomDocumentTypes)
     * - 주요 처리 흐름: 협력사 필수 품질서류 관리 도메인 비즈니스 로직 수행 및 표준 응답 반환
     * - 접근 권한: hasAnyRole('ADMIN', 'QUALITY', 'QUALITY_TEAM', 'MANUFACTURER')
     * - 예외 처리: 인증/권한 미충족(401/403) 또는 잘못된 입력 시 GlobalExceptionHandler 표준 에러 반환
     */
    @Operation(summary = "협력사 필수 품질서류 관리 목록/상세 조회 (getCustomDocumentTypes)", description = "협력사 필수 품질서류 관리 GET 엔드포인트(/custom-types) - 권한: @perm.can('documentRequests', 'VIEW') or @perm.isManufacturer() or (@perm.can('documentTypeConfig', 'VIEW') and !@perm.isManufacturer())")
    @GetMapping("/custom-types")
    @PreAuthorize("@perm.can('documentRequests', 'VIEW') or @perm.isManufacturer() or (@perm.can('documentTypeConfig', 'VIEW') and !@perm.isManufacturer())")
    public ResponseEntity<?> getCustomDocumentTypes() {
        return ResponseEntity.ok(customDocumentTypeRepository.findAll());
    }

    /**
     * 관리자용 신규 커스텀 주기 서류 종류 추가
     */
    @Operation(summary = "협력사 필수 품질서류 관리 신규 등록/제출 (createCustomDocumentType)", description = "협력사 필수 품질서류 관리 POST 엔드포인트(/custom-types) - 권한: hasAnyRole('ADMIN', 'QUALITY')")
    @PostMapping("/custom-types")
    @PreAuthorize("@perm.can('documentRequests', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> createCustomDocumentType(@RequestBody CustomDocumentType reqType) {
        if (reqType.getName() == null || reqType.getName().trim().isEmpty()) {
            return ResponseEntity.badRequest().body("{\"message\": \"문서명은 필수 입력 항목입니다.\"}");
        }
        if (reqType.getScope() == null) {
            return ResponseEntity.badRequest().body("{\"message\": \"적용 범위(PRODUCT/MANUFACTURER)를 선택해야 합니다.\"}");
        }
        if (reqType.getPeriodMonths() == null) {
            reqType.setPeriodMonths(12); // 디폴트 1년
        }

        try {
            reqType.setId(null);
            CustomDocumentType saved = customDocumentTypeRepository.save(reqType);
            
            // 기존 등록 대상들에 대해서도 요구 조건을 일제히 스케줄링 생성 트리거 작동
            requestService.initializeCustomRequirementsForAllTargets(saved);
            
            return ResponseEntity.ok(saved);
        } catch (Exception e) {
            log.error("Failed to create custom document type: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body("{\"error\": \"저장 실패\", \"message\": \"" + e.getMessage() + "\"}");
        }
    }

    /**
     * 커스텀 서류 종류 비활성화 및 수정 처리
     */
    @Operation(summary = "협력사 필수 품질서류 관리 수정/상태 전이 (updateCustomDocumentType)", description = "협력사 필수 품질서류 관리 PUT 엔드포인트(/custom-types/{id}) - 권한: hasAnyRole('ADMIN', 'QUALITY')")
    @PutMapping("/custom-types/{id}")
    @PreAuthorize("@perm.can('documentRequests', 'EDIT') and !@perm.isManufacturer()")
    public ResponseEntity<?> updateCustomDocumentType(
            @PathVariable Long id,
            @RequestBody CustomDocumentType reqData
    ) {
        return customDocumentTypeRepository.findById(id)
                .map(existing -> {
                    if (reqData.getIsActive() != null) {
                        existing.setIsActive(reqData.getIsActive());
                    }
                    if (reqData.getName() != null) {
                        existing.setName(reqData.getName());
                    }
                    CustomDocumentType saved = customDocumentTypeRepository.save(existing);
                    return ResponseEntity.ok(saved);
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @Data
    public static class ReRequestPayload {
        private String recipientEmail;
    }
}
