package com.example.ims.service;

import com.example.ims.config.RoleConstants;
import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 전자결재(Approval) 문서의 상신, 승인, 반려, 회수, 재상신, 결재함 조회 및 사후 연동을 총괄하는 핵심 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 사내 QMS 전자결재 워크플로우(상신 → 순차/병렬 결재 → 최종 승인/반려/회수/재상신)와
 * 원천 도메인(출하승인, 클레임, 생산감리, 제조사Audit, 통제문서) 상태 자동 연동을 수행합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>결재 상신 시 사전 품질/NCR 차단 검증, 중복 상신 방지, 결재선 인스턴스 생성 및 알림 발송</li>
 *   <li>단계별 승인·반려·회수·재상신 처리 및 결재 이력({@link ApprovalHistoryLog}) 적재</li>
 *   <li>최종 승인 시 Post-Approval Hook을 통한 원천 엔티티 상태 자동 전이</li>
 *   <li>결재함 탭별 페이징 조회, 읽음 처리(단건/배치/전체), 미열람 건수 집계</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>제조사({@code ROLE_MANUFACTURER}) 계정의 사내 결재 시스템 접근을 전면 차단</li>
 *   <li>상세 조회 시 기안자 또는 결재선 참여자(관리자 제외)만 열람 가능하도록 IDOR 방어 적용</li>
 *   <li>Post-Approval Hook 실패 시 감사 로그 기록 후 예외를 전파하여 승인 트랜잭션 롤백 보장</li>
 *   <li>읽음 처리는 배치 조회/저장으로 중복 쿼리 최소화 및 유니크 제약 경합 예외 방어</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link ApprovalDocumentRepository}, {@link ApprovalStepInstanceRepository}, {@link ApprovalHistoryLogRepository},
 * {@link ApprovalTemplateRepository}, {@link NotificationService}, {@link EmailService}, {@link AuditLogService}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ApprovalService {

    private final ApprovalDocumentRepository documentRepository;
    private final ApprovalStepInstanceRepository stepInstanceRepository;
    private final ApprovalHistoryLogRepository historyLogRepository;
    private final ApprovalDocTypeRepository docTypeRepository;
    private final ApprovalTemplateRepository templateRepository;
    private final DepartmentPositionService positions;
    private final NotificationRuleRepository notificationRuleRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final EmailService emailService;
    private final AuditLogService auditLogService;
    private final WmsInboundRepository wmsInboundRepository;
    private final ClaimRepository claimRepository;
    private final com.example.ims.repository.ClaimHistoryRepository claimHistoryRepository;
    private final ProductionAuditRepository productionAuditRepository;
    private final ManufacturerAuditRepository manufacturerAuditRepository;
    private final ApprovalDocumentReadRepository readRepository;
    private final ControlledDocumentRepository controlledDocumentRepository;
    private final NonConformanceReportRepository ncrRepository;
    private final PermissionService permissionService;

    // ═══════════════════════════════════════════
    // 1. Submit (상신)
    // ═══════════════════════════════════════════

    /**
     * 신규 결재 문서를 상신하고 결재선 인스턴스 생성 및 첫 단계 결재자 알림을 발송합니다.
     *
     * @param dto      결재 상신 요청 DTO
     * @param username 상신자 계정명
     * @return 생성된 결재 문서 상세 DTO
     * @throws IllegalArgumentException 사용자/문서유형/결재선 미존재 시
     * @throws IllegalStateException    비활성 문서유형, 품질 부적합/미해결 NCR 존재, 중복 상신 시
     */
    @Transactional
    public ApprovalDocumentDetailDto submitApproval(ApprovalSubmitRequestDto dto, String username) {
        User submitter = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
        validateNotManufacturer(submitter);

        ApprovalDocType docType = docTypeRepository.findByCode(dto.getDocTypeCode())
                .orElseThrow(() -> new IllegalArgumentException("문서 유형을 찾을 수 없습니다: " + dto.getDocTypeCode()));

        if (Boolean.FALSE.equals(docType.getIsActive())) {
            throw new IllegalStateException("해당 결재 문서 유형('" + docType.getName() + "')은 현재 비활성화(중지) 상태이므로 상신할 수 없습니다.");
        }
        requireSubmitPermission(submitter, docType);

        // 0단계 사전 품질 검사 및 부적합(NCR) 유효성 검증 (D-3 & Step 14: 부적합 및 미해결 NCR 건 결재 상신 우회 차단)
        if (dto.getSourceRecordId() != null && "MARKET_RELEASE".equalsIgnoreCase(dto.getDocTypeCode())) {
            wmsInboundRepository.findById(dto.getSourceRecordId()).ifPresent(inbound -> {
                if ("부적합".equalsIgnoreCase(inbound.getFinalInspectionResult())
                        || "부적합".equalsIgnoreCase(inbound.getInboundInspectionResult())) {
                    throw new IllegalStateException("품질 검사 결과가 '부적합'인 입고 건은 출하 승인(MARKET_RELEASE)을 상신할 수 없습니다. (입고 ID: " + dto.getSourceRecordId() + ")");
                }
                if (ncrRepository != null) {
                    List<NcrStatus> blockingStatuses = List.of(
                            NcrStatus.SUBMITTED, NcrStatus.UNDER_INVESTIGATION,
                            NcrStatus.DISPOSITION_PENDING, NcrStatus.REWORK_IN_PROGRESS
                    );
                    boolean hasBlocking = false;
                    if (inbound.getLotNumber() != null && !inbound.getLotNumber().isBlank()) {
                        hasBlocking = !ncrRepository.findByLotNumberAndStatusIn(inbound.getLotNumber(), blockingStatuses).isEmpty();
                    }
                    if (!hasBlocking) {
                        hasBlocking = !ncrRepository.findBySourceRecordIdAndStatusIn(inbound.getId(), blockingStatuses).isEmpty();
                    }
                    if (hasBlocking) {
                        throw new IllegalStateException("해당 입고/LOT 건에 대해 미해결 부적합 보고서(NCR)가 존재하여 출하 승인(MARKET_RELEASE)을 상신할 수 없습니다. (입고 ID: " + dto.getSourceRecordId() + ")");
                    }
                }
            });
        }

        ApprovalTemplate template = templateRepository.findByDocTypeCodeAndIsCurrentTrue(dto.getDocTypeCode())
                .orElse(null);

        boolean hasAdhocApprovers = (dto.getAdhocApproverUserIds() != null && !dto.getAdhocApproverUserIds().isEmpty())
                || (dto.getAdhocConsensusUserIds() != null && !dto.getAdhocConsensusUserIds().isEmpty());
        if (template == null && !hasAdhocApprovers) {
            throw new IllegalArgumentException("해당 문서 유형에 기본 결재선 템플릿이 없으므로, [결재라인 지정]에서 결재자를 직접 선택해 주십시오.");
        }

        Long effectiveSourceRecordId = dto.getSourceRecordId() != null ? dto.getSourceRecordId() : dto.getReferenceId();
        String effectiveReferenceType = (dto.getReferenceType() != null && !dto.getReferenceType().isBlank())
                ? dto.getReferenceType().trim().toUpperCase()
                : docType.getCode();
        Long effectiveReferenceId = dto.getReferenceId() != null ? dto.getReferenceId() : effectiveSourceRecordId;

        // 중복 상신 체크 (동일 소속 원본 레코드에 대해 이미 진행 중인 결재가 있는 경우, sourceRecordId가 있을 때만 검사)
        if (effectiveSourceRecordId != null) {
            documentRepository.findFirstByDocTypeCodeAndSourceRecordIdAndStatusInOrderByCreatedAtDesc(
                    dto.getDocTypeCode(), effectiveSourceRecordId, List.of("PENDING")
            ).ifPresent(existing -> {
                throw new IllegalStateException("해당 건에 대해 이미 진행 중인 결재가 존재합니다. (문서번호: " + existing.getId() + ")");
            });
        }

        // 1. 문서 인스턴스 생성
        ApprovalDocument doc = ApprovalDocument.builder()
                .docType(docType)
                .sourceRecordId(effectiveSourceRecordId)
                .referenceType(effectiveReferenceType)
                .referenceId(effectiveReferenceId)
                .template(template)
                .title(dto.getTitle() != null && !dto.getTitle().isBlank()
                        ? dto.getTitle()
                        : String.format("[%s] %s 결재 요청", docType.getName(), submitter.getName()))
                .content(dto.getContent())
                .retentionPeriod(dto.getRetentionPeriod() != null ? dto.getRetentionPeriod() : "5년")
                .status("PENDING")
                .submittedBy(submitter)
                .submittedAt(LocalDateTime.now())
                .parentDocumentId(dto.getParentDocumentId())
                .stepInstances(new ArrayList<>())
                .build();

        ApprovalDocument savedDoc = documentRepository.save(doc);

        // 통제문서(DMS) 상신 연동: 검토중(UNDER_REVIEW) 상태 전이 및 결재문서 ID 연결
        if (docType != null && "CONTROLLED_DOC".equalsIgnoreCase(docType.getCode()) && dto.getSourceRecordId() != null) {
            controlledDocumentRepository.findById(dto.getSourceRecordId()).ifPresent(cd -> {
                cd.setStatus(ControlledDocStatus.UNDER_REVIEW);
                cd.setApprovalDocId(savedDoc.getId());
                controlledDocumentRepository.save(cd);
            });
        }

        // 2. 결재선 인스턴스 생성 및 저장
        List<ApprovalStepInstance> instances = createStepInstances(savedDoc, template, dto, submitter);
        requireFinalApprovers(savedDoc, instances);
        List<ApprovalStepInstance> savedInstances = stepInstanceRepository.saveAll(instances);
        savedDoc.setStepInstances(savedInstances);

        // 3. 감사 로그 기록
        ApprovalHistoryLog logEntry = ApprovalHistoryLog.builder()
                .document(savedDoc)
                .actorUser(submitter)
                .action("SUBMIT")
                .detailJson(dto.getComment() != null ? dto.getComment() : "결재 상신")
                .build();
        historyLogRepository.save(logEntry);

        // 4. 첫 번째 단계(min stepOrder) 결재자들에게 알림 발송
        int firstStepOrder = instances.stream()
                .filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                .mapToInt(ApprovalStepInstance::getStepOrder)
                .min()
                .orElse(1);

        List<User> firstApprovers = instances.stream()
                .filter(s -> s.getStepOrder() == firstStepOrder && !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                .map(ApprovalStepInstance::getAssigneeUser)
                .distinct()
                .collect(Collectors.toList());

        notifyUsers("MY_TURN", firstApprovers, savedDoc,
                "결재 요청: " + savedDoc.getTitle(),
                String.format("%s님이 '%s' 결재를 상신하였습니다. 승인 처리가 필요합니다.", submitter.getName(), savedDoc.getTitle()));

        // 참조자들에게 알림 발송
        List<User> refUsers = instances.stream()
                .filter(s -> "REFERENCE".equalsIgnoreCase(s.getStepType()))
                .map(ApprovalStepInstance::getAssigneeUser)
                .distinct()
                .collect(Collectors.toList());

        notifyUsers("REFERENCE_TAGGED", refUsers, savedDoc,
                "결재 문서 참조: " + savedDoc.getTitle(),
                String.format("%s님이 상신한 '%s' 결재 문서에 참조자로 지정되었습니다.", submitter.getName(), savedDoc.getTitle()));

        return getDocumentDetail(savedDoc.getId(), username);
    }

    // ═══════════════════════════════════════════
    // 2. Approve (승인)
    // ═══════════════════════════════════════════

    /**
     * 현재 차례의 결재 단계를 승인 처리하고, 모든 단계 완료 시 최종 승인 및 사후 연동을 실행합니다.
     *
     * @param documentId 결재 문서 ID
     * @param dto        승인 의견 DTO
     * @param username   승인자 계정명
     * @return 갱신된 결재 문서 상세 DTO
     * @throws IllegalStateException 진행 중이 아닌 문서이거나 현재 승인 권한이 없는 경우
     */
    @Transactional
    public ApprovalDocumentDetailDto approve(Long documentId, ApprovalActionRequestDto dto, String username) {
        User approver = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
        validateNotManufacturer(approver);

        ApprovalDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("결재 문서를 찾을 수 없습니다. ID: " + documentId));

        // P2-8: 직무 분리 — 기안자는 본인이 상신한 문서를 승인할 수 없음 (관리자 동일)
        if (doc.getSubmittedBy() != null && doc.getSubmittedBy().getId() != null
                && doc.getSubmittedBy().getId().equals(approver.getId())) {
            throw new org.springframework.security.access.AccessDeniedException("기안자는 본인이 상신한 문서를 승인할 수 없습니다.");
        }

        if (!"PENDING".equalsIgnoreCase(doc.getStatus())) {
            throw new IllegalStateException("진행 중인 결재 문서만 승인할 수 있습니다. 현재 상태: " + doc.getStatus());
        }

        // 현재 본인 차례의 PENDING 인스턴스 찾기
        List<ApprovalStepInstance> allSteps = stepInstanceRepository.findByDocumentIdOrderByStepOrderAscIdAsc(documentId);

        // 현재 진행 중인 최소 stepOrder 찾기
        int currentActiveOrder = allSteps.stream()
                .filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()) && "PENDING".equalsIgnoreCase(s.getStatus()))
                .mapToInt(ApprovalStepInstance::getStepOrder)
                .min()
                .orElseThrow(() -> new IllegalStateException("대기 중인 결재 단계가 없습니다."));

        ApprovalStepInstance myStep = allSteps.stream()
                .filter(s -> s.getStepOrder() == currentActiveOrder
                        && s.getAssigneeUser().getId().equals(approver.getId())
                        && "PENDING".equalsIgnoreCase(s.getStatus())
                        && !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("현재 승인 권한이 없거나 이미 처리된 단계입니다."));

        // 이 승인으로 결재가 끝나면 승인하는 계정의 업무 칸을 다시 확인한다.
        boolean completes = allSteps.stream().noneMatch(s -> s != myStep
                && !"REFERENCE".equalsIgnoreCase(s.getStepType()) && "PENDING".equalsIgnoreCase(s.getStatus()));
        if (completes) {
            requireFinalCell(doc, approver, "최종 승인할 수 없습니다.");
        }

        myStep.setStatus("APPROVED");
        myStep.setComment(dto != null ? dto.getComment() : null);
        myStep.setProcessedAt(LocalDateTime.now());
        if (myStep.getReadAt() == null) {
            myStep.setReadAt(LocalDateTime.now());
        }
        stepInstanceRepository.save(myStep);

        // 감사 로그
        historyLogRepository.save(ApprovalHistoryLog.builder()
                .document(doc)
                .actorUser(approver)
                .action("APPROVE")
                .detailJson(dto != null && dto.getComment() != null ? dto.getComment() : "승인 완료")
                .build());

        // 동일 stepOrder 내 다른 필수 결재자가 아직 PENDING인지 확인 (병렬 처리 지원)
        long pendingInSameOrder = stepInstanceRepository.countByDocumentIdAndStepOrderAndStatusNot(
                documentId, currentActiveOrder, "APPROVED");

        if (pendingInSameOrder == 0) {
            // 현재 단계 전원 승인 완료 -> 다음 단계 확인
            OptionalInt nextOrderOpt = allSteps.stream()
                    .filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType())
                            && s.getStepOrder() > currentActiveOrder
                            && "PENDING".equalsIgnoreCase(s.getStatus()))
                    .mapToInt(ApprovalStepInstance::getStepOrder)
                    .min();

            if (nextOrderOpt.isPresent()) {
                // 다음 단계 활성화 알림
                int nextOrder = nextOrderOpt.getAsInt();
                List<User> nextApprovers = allSteps.stream()
                        .filter(s -> s.getStepOrder() == nextOrder && !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                        .map(ApprovalStepInstance::getAssigneeUser)
                        .distinct()
                        .collect(Collectors.toList());

                notifyUsers("MY_TURN", nextApprovers, doc,
                        "결재 요청: " + doc.getTitle(),
                        String.format("이전 단계 승인이 완료되어 '%s' 결재 차례가 되었습니다.", doc.getTitle()));
            } else {
                // 최종 승인 완료!
                doc.setStatus("APPROVED");
                doc.setCompletedAt(LocalDateTime.now());
                documentRepository.save(doc);

                // 원천 레코드 상태 자동 갱신 (Post-Approval Hook)
                handlePostApprovalAction(doc);

                // 상신자에게 최종 승인 알림
                notifyUsers("APPROVED", List.of(doc.getSubmittedBy()), doc,
                        "결재 완료 (최종 승인): " + doc.getTitle(),
                        String.format("상신하신 결재 문서 '%s'가 모든 결재선의 승인을 받아 최종 완료되었습니다.", doc.getTitle()));
            }
        }

        return getDocumentDetail(documentId, username);
    }

    /**
     * 최종 승인 완료 후 문서 유형에 따라 원천 도메인(입고출하, 클레임, 감리, 통제문서) 상태를 갱신합니다.
     *
     * @param doc 최종 승인된 결재 문서
     * @throws IllegalStateException 사후 연동 검증 실패 또는 처리 오류 시 (트랜잭션 롤백 유도)
     */
    private void handlePostApprovalAction(ApprovalDocument doc) {
        if (doc == null || doc.getSourceRecordId() == null || doc.getDocType() == null) {
            return;
        }

        String docTypeCode = doc.getDocType().getCode();
        Long sourceId = doc.getSourceRecordId();

        try {
            if ("MARKET_RELEASE".equalsIgnoreCase(docTypeCode)) {
                WmsInbound inbound = wmsInboundRepository.findById(sourceId)
                        .orElseThrow(() -> new IllegalStateException("출하 승인 대상 입고 건을 찾을 수 없습니다. (입고 ID: " + sourceId + ")"));

                if (inbound.isDeleted()) {
                    throw new IllegalStateException("삭제된 입고 건은 출하 승인할 수 없습니다. (입고 ID: " + sourceId + ")");
                }

                // D-3 & Step 14: 완제품 검사 결과 또는 입고 검사 결과가 '부적합'이거나 미해결 NCR이 존재하는 경우 출하 승인 차단
                if ("부적합".equalsIgnoreCase(inbound.getFinalInspectionResult())
                        || "부적합".equalsIgnoreCase(inbound.getInboundInspectionResult())) {
                    throw new IllegalStateException("품질 검사 결과가 '부적합'인 입고 건은 최종 출하 승인 처리할 수 없습니다. (입고 ID: " + sourceId + ")");
                }
                if (ncrRepository != null) {
                    List<NcrStatus> blockingStatuses = List.of(
                            NcrStatus.SUBMITTED, NcrStatus.UNDER_INVESTIGATION,
                            NcrStatus.DISPOSITION_PENDING, NcrStatus.REWORK_IN_PROGRESS
                    );
                    boolean hasBlocking = false;
                    if (inbound.getLotNumber() != null && !inbound.getLotNumber().isBlank()) {
                        hasBlocking = !ncrRepository.findByLotNumberAndStatusIn(inbound.getLotNumber(), blockingStatuses).isEmpty();
                    }
                    if (!hasBlocking) {
                        hasBlocking = !ncrRepository.findBySourceRecordIdAndStatusIn(inbound.getId(), blockingStatuses).isEmpty();
                    }
                    if (hasBlocking) {
                        throw new IllegalStateException("해당 입고/LOT 건에 대해 미해결 부적합 보고서(NCR)가 존재하여 최종 출하 승인 처리할 수 없습니다. (입고 ID: " + sourceId + ")");
                    }
                }

                inbound.setOverallStatus(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE);
                inbound.setFinalInspectionResult("적합");
                if (inbound.getQualityDecisionDate() == null || inbound.getQualityDecisionDate().trim().isEmpty()) {
                    inbound.setQualityDecisionDate(java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE));
                }
                inbound.setLastModifiedBy(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getName() : "전자결재 시스템");
                wmsInboundRepository.save(inbound);
                log.info("[Approval Hook] MARKET_RELEASE 결재 승인 연동 완료: 입고 ID {}, 상태 5. 최종 검사 완료 전환", sourceId);

            } else if ("CLAIM_REPORT".equalsIgnoreCase(docTypeCode)) {
                Claim claim = claimRepository.findById(sourceId)
                        .orElseThrow(() -> new IllegalStateException("대책보고서 승인 대상 클레임을 찾을 수 없습니다. (클레임 ID: " + sourceId + ")"));

                if (claim.isDeleted()) {
                    throw new IllegalStateException("삭제된 클레임 건은 대책보고서 승인으로 종결할 수 없습니다. (클레임 ID: " + sourceId + ")");
                }

                // D-4: 원인 분석 및 재발방지 대책 수립 여부 검증 (조사 미완료 건 강제 종결 차단)
                boolean hasRootCause = (claim.getRootCauseAnalysis() != null && !claim.getRootCauseAnalysis().trim().isEmpty())
                        || (claim.getMfrRootCauseAnalysis() != null && !claim.getMfrRootCauseAnalysis().trim().isEmpty());
                boolean hasPreventative = (claim.getPreventativeAction() != null && !claim.getPreventativeAction().trim().isEmpty())
                        || (claim.getMfrPreventativeAction() != null && !claim.getMfrPreventativeAction().trim().isEmpty());
                boolean isAlreadyInResolvingStage = claim.getQualityStatus() != null &&
                        (claim.getQualityStatus().contains("대책") || claim.getQualityStatus().contains("원인") || claim.getQualityStatus().contains("종결"));

                if (!isAlreadyInResolvingStage && !hasRootCause && !hasPreventative) {
                    throw new IllegalStateException("원인 분석 및 대책 수립이 완료되지 않은 클레임은 대책보고서 승인으로 종결할 수 없습니다. (클레임 ID: " + sourceId + ")");
                }

                claimHistoryRepository.save(com.example.ims.entity.ClaimHistory.builder()
                        .claimId(sourceId).modifier("시스템 (결재 승인)").fieldName("QualityStatus")
                        .oldValue(claim.getQualityStatus())
                        .newValue(com.example.ims.entity.ClaimStatus.TERMINATED.getValue()).build());
                claim.setQualityStatus(com.example.ims.entity.ClaimStatus.TERMINATED.getValue());
                if (claim.getTerminationDate() == null) {
                    claim.setTerminationDate(java.time.LocalDate.now());
                }
                claimRepository.save(claim);
                log.info("[Approval Hook] CLAIM_REPORT 결재 승인 연동 완료: 클레임 ID {}, 종결 전환", sourceId);

            } else if ("PROD_AUDIT".equalsIgnoreCase(docTypeCode)) {
                productionAuditRepository.findById(sourceId).ifPresent(audit -> {
                    audit.setStatus("APPROVED");
                    productionAuditRepository.save(audit);
                    log.info("[Approval Hook] PROD_AUDIT 결재 승인 연동 완료: 생산감리 ID {}, APPROVED 전환", sourceId);
                });
            } else if ("MFR_AUDIT".equalsIgnoreCase(docTypeCode)) {
                manufacturerAuditRepository.findById(sourceId).ifPresent(audit -> {
                    audit.setModifierInfo(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getName() + " (전자결재 최종승인)" : "전자결재 최종승인");
                    manufacturerAuditRepository.save(audit);
                    log.info("[Approval Hook] MFR_AUDIT 결재 승인 연동 완료: 제조사Audit ID {}, 승인완료 기록", sourceId);
                });
            } else if ("CONTROLLED_DOC".equalsIgnoreCase(docTypeCode)) {
                controlledDocumentRepository.findById(sourceId).ifPresent(cd -> {
                    controlledDocumentRepository.findFirstByDocNoAndStatusAndIsDeletedFalse(cd.getDocNo(), ControlledDocStatus.EFFECTIVE)
                            .ifPresent(existingEffective -> {
                                if (!existingEffective.getId().equals(cd.getId())) {
                                    existingEffective.setStatus(ControlledDocStatus.SUPERSEDED);
                                    existingEffective.setUpdatedBy("전자결재 최종승인");
                                    controlledDocumentRepository.save(existingEffective);
                                }
                            });
                    cd.setStatus(ControlledDocStatus.EFFECTIVE);
                    if (cd.getEffectiveDate() == null) {
                        cd.setEffectiveDate(java.time.LocalDate.now());
                    }
                    cd.setApprovalDocId(doc.getId());
                    cd.setUpdatedBy("전자결재 시스템");
                    controlledDocumentRepository.save(cd);
                    log.info("[Approval Hook] CONTROLLED_DOC 결재 승인 연동 완료: 통제문서 ID {}, 배포(EFFECTIVE) 전환", sourceId);
                });
            }
        } catch (Exception ex) {
            // D-5: 연동 실패 시 예외를 삼키지 않고 감사로그 기록 후 예외를 전파하여 트랜잭션 롤백 보장
            log.error("[Approval Hook] 사후 연동 처리 중 오류 발생 (문서 ID: {}, 유형: {}): {}", doc.getId(), docTypeCode, ex.getMessage(), ex);
            try {
                auditLogService.logAction(
                        doc.getSubmittedBy() != null ? doc.getSubmittedBy().getUsername() : "system",
                        "APPROVAL_HOOK_ERROR",
                        String.format("결재 승인 사후 연동 실패 (문서 ID: %d, 유형: %s, 원천 ID: %d)", doc.getId(), docTypeCode, sourceId),
                        ex.getMessage() != null ? ex.getMessage() : "Unknown error"
                );
            } catch (Exception logEx) {
                log.warn("[Approval Hook] 감사로그 기록 실패: {}", logEx.getMessage());
            }
            if (ex instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException("결재 승인 사후 연동 처리 중 오류가 발생하여 승인이 롤백되었습니다: " + ex.getMessage(), ex);
        }
    }

    // ═══════════════════════════════════════════
    // 3. Reject (반려)
    // ═══════════════════════════════════════════

    /**
     * 결재 문서를 반려 처리하고 잔여 대기 단계를 SKIPPED로 전환하며 상신자에게 알림을 발송합니다.
     *
     * @param documentId 결재 문서 ID
     * @param dto        반려 사유(필수)가 포함된 요청 DTO
     * @param username   반려자 계정명
     * @return 갱신된 결재 문서 상세 DTO
     * @throws IllegalArgumentException 반려 사유가 누락된 경우
     * @throws IllegalStateException    진행 중이 아닌 문서이거나 반려 권한이 없는 경우
     */
    @Transactional
    public ApprovalDocumentDetailDto reject(Long documentId, ApprovalActionRequestDto dto, String username) {
        if (dto == null || dto.getComment() == null || dto.getComment().trim().isBlank()) {
            throw new IllegalArgumentException("반려 사유(Comment)를 필수로 입력해야 합니다.");
        }

        User approver = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
        validateNotManufacturer(approver);

        ApprovalDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("결재 문서를 찾을 수 없습니다. ID: " + documentId));

        if (!"PENDING".equalsIgnoreCase(doc.getStatus())) {
            throw new IllegalStateException("진행 중인 결재 문서만 반려할 수 있습니다.");
        }

        List<ApprovalStepInstance> allSteps = stepInstanceRepository.findByDocumentIdOrderByStepOrderAscIdAsc(documentId);

        int currentActiveOrder = allSteps.stream()
                .filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()) && "PENDING".equalsIgnoreCase(s.getStatus()))
                .mapToInt(ApprovalStepInstance::getStepOrder)
                .min()
                .orElseThrow(() -> new IllegalStateException("대기 중인 결재 단계가 없습니다."));

        ApprovalStepInstance myStep = allSteps.stream()
                .filter(s -> s.getStepOrder() == currentActiveOrder
                        && s.getAssigneeUser().getId().equals(approver.getId())
                        && "PENDING".equalsIgnoreCase(s.getStatus())
                        && !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("현재 반려 권한이 없거나 이미 처리된 단계입니다."));

        // 1. 본인 단계 REJECTED
        myStep.setStatus("REJECTED");
        myStep.setComment(dto.getComment().trim());
        myStep.setProcessedAt(LocalDateTime.now());
        if (myStep.getReadAt() == null) {
            myStep.setReadAt(LocalDateTime.now());
        }
        stepInstanceRepository.save(myStep);

        // 2. 다른 모든 미처리 PENDING 단계 SKIPPED 처리
        for (ApprovalStepInstance step : allSteps) {
            if (!step.getId().equals(myStep.getId()) && "PENDING".equalsIgnoreCase(step.getStatus())) {
                step.setStatus("SKIPPED");
                stepInstanceRepository.save(step);
            }
        }

        // 3. 문서 상태 REJECTED
        doc.setStatus("REJECTED");
        doc.setCompletedAt(LocalDateTime.now());
        documentRepository.save(doc);

        // 4. 감사 로그
        historyLogRepository.save(ApprovalHistoryLog.builder()
                .document(doc)
                .actorUser(approver)
                .action("REJECT")
                .detailJson("반려 사유: " + dto.getComment().trim())
                .build());

        // 5. 상신자에게 반려 알림
        notifyUsers("REJECTED", List.of(doc.getSubmittedBy()), doc,
                "결재 반려: " + doc.getTitle(),
                String.format("상신하신 결재 문서 '%s'가 %s님에 의해 반려되었습니다. (사유: %s)",
                        doc.getTitle(), approver.getName(), dto.getComment().trim()));

        // 통제문서(DMS) 반려 연동: 반려 시 작성중(DRAFT) 상태로 환원
        if (doc.getDocType() != null && "CONTROLLED_DOC".equalsIgnoreCase(doc.getDocType().getCode()) && doc.getSourceRecordId() != null) {
            controlledDocumentRepository.findById(doc.getSourceRecordId()).ifPresent(cd -> {
                cd.setStatus(ControlledDocStatus.DRAFT);
                controlledDocumentRepository.save(cd);
            });
        }

        return getDocumentDetail(documentId, username);
    }

    // ═══════════════════════════════════════════
    // 4. Recall (회수)
    // ═══════════════════════════════════════════

    /**
     * 상신자가 아직 결재가 진행되지 않은 문서를 회수(RECALLED) 처리합니다.
     *
     * @param documentId 결재 문서 ID
     * @param username   상신자 계정명
     * @return 갱신된 결재 문서 상세 DTO
     * @throws IllegalStateException 본인이 상신하지 않았거나 이미 승인/반려가 진행된 경우
     */
    @Transactional
    public ApprovalDocumentDetailDto recall(Long documentId, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
        validateNotManufacturer(user);

        ApprovalDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("결재 문서를 찾을 수 없습니다. ID: " + documentId));

        if (!doc.getSubmittedBy().getId().equals(user.getId())) {
            throw new IllegalStateException("본인이 상신한 결재 문서만 회수할 수 있습니다.");
        }

        if (!"PENDING".equalsIgnoreCase(doc.getStatus())) {
            throw new IllegalStateException("진행 중인 결재 문서만 회수할 수 있습니다.");
        }

        List<ApprovalStepInstance> allSteps = stepInstanceRepository.findByDocumentIdOrderByStepOrderAscIdAsc(documentId);

        // 결재선 중 한 명이라도 이미 승인/반려했는지 검증
        boolean anyProcessed = allSteps.stream()
                .filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                .anyMatch(s -> "APPROVED".equalsIgnoreCase(s.getStatus()) || "REJECTED".equalsIgnoreCase(s.getStatus()));

        if (anyProcessed) {
            throw new IllegalStateException("이미 결재가 진행(승인/반려)된 문서는 회수할 수 없습니다.");
        }

        // 모든 미처리 단계 SKIPPED 처리
        for (ApprovalStepInstance step : allSteps) {
            if ("PENDING".equalsIgnoreCase(step.getStatus())) {
                step.setStatus("SKIPPED");
                stepInstanceRepository.save(step);
            }
        }

        doc.setStatus("RECALLED");
        doc.setCompletedAt(LocalDateTime.now());
        documentRepository.save(doc);

        historyLogRepository.save(ApprovalHistoryLog.builder()
                .document(doc)
                .actorUser(user)
                .action("RECALL")
                .detailJson("상신자에 의한 결재 회수")
                .build());

        return getDocumentDetail(documentId, username);
    }

    // ═══════════════════════════════════════════
    // 4-1. Resubmit (수정 후 재상신)
    // ═══════════════════════════════════════════

    /**
     * 회수(RECALLED) 또는 반려(REJECTED)된 문서를 수정하여 신규 결재선으로 재상신합니다.
     *
     * @param documentId 결재 문서 ID
     * @param dto        수정된 내용 및 결재선 정보 DTO
     * @param username   상신자 계정명
     * @return 재상신된 결재 문서 상세 DTO
     * @throws IllegalStateException 본인 문서가 아니거나 회수/반려 상태가 아닌 경우
     */
    @Transactional
    public ApprovalDocumentDetailDto resubmit(Long documentId, ApprovalSubmitRequestDto dto, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
        validateNotManufacturer(user);

        ApprovalDocument doc = documentRepository.findDetailById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("결재 문서를 찾을 수 없습니다. ID: " + documentId));

        if (!doc.getSubmittedBy().getId().equals(user.getId())) {
            throw new IllegalStateException("본인이 상신한 결재 문서만 재상신할 수 있습니다.");
        }

        if (!"RECALLED".equalsIgnoreCase(doc.getStatus()) && !"REJECTED".equalsIgnoreCase(doc.getStatus())) {
            throw new IllegalStateException("회수 또는 반려된 문서만 재상신할 수 있습니다. 현재 상태: " + doc.getStatus());
        }
        requireSubmitPermission(user, doc.getDocType());

        if (dto.getTitle() != null && !dto.getTitle().isBlank()) {
            doc.setTitle(dto.getTitle());
        }
        if (dto.getContent() != null) {
            doc.setContent(dto.getContent());
        }
        if (dto.getRetentionPeriod() != null) {
            doc.setRetentionPeriod(dto.getRetentionPeriod());
        }
        if (dto.getSourceRecordId() != null) {
            doc.setSourceRecordId(dto.getSourceRecordId());
        }
        if (dto.getReferenceType() != null && !dto.getReferenceType().isBlank()) {
            doc.setReferenceType(dto.getReferenceType().trim().toUpperCase());
        } else if (doc.getReferenceType() == null && doc.getDocType() != null) {
            doc.setReferenceType(doc.getDocType().getCode());
        }
        if (dto.getReferenceId() != null) {
            doc.setReferenceId(dto.getReferenceId());
        } else if (doc.getReferenceId() == null && doc.getSourceRecordId() != null) {
            doc.setReferenceId(doc.getSourceRecordId());
        }
        doc.setStatus("PENDING");
        doc.setSubmittedAt(LocalDateTime.now());
        doc.setCompletedAt(null);

        // 단계 행은 새 결재선으로 바뀌므로, 지우기 전에 이전 결재선과 처리 결과를 이력에 남긴다.
        String previousLine = describeLine(doc);
        if (!previousLine.isEmpty()) {
            historyLogRepository.save(ApprovalHistoryLog.builder()
                    .document(doc)
                    .actorUser(user)
                    .action("PREVIOUS_LINE")
                    .detailJson(previousLine)
                    .build());
        }

        // 기존 결재 단계 초기화 및 신규 단계 등록 (orphanRemoval 자동 처리)
        if (doc.getStepInstances() != null) {
            doc.getStepInstances().clear();
        } else {
            doc.setStepInstances(new ArrayList<>());
        }

        // 신규 결재선 생성 및 컬렉션에 추가
        // 옛 결재선이 아니라 지금의 최신 결재선을 쓴다.
        ApprovalTemplate template = templateRepository.findByDocTypeCodeAndIsCurrentTrue(doc.getDocType().getCode())
                .orElse(null);
        doc.setTemplate(template);
        List<ApprovalStepInstance> newInstances = createStepInstances(doc, template, dto, user);
        requireFinalApprovers(doc, newInstances);
        for (ApprovalStepInstance step : newInstances) {
            step.setDocument(doc);
            doc.getStepInstances().add(step);
        }
        documentRepository.save(doc);

        // 감사 로그 기록
        historyLogRepository.save(ApprovalHistoryLog.builder()
                .document(doc)
                .actorUser(user)
                .action("RESUBMIT")
                .detailJson(dto.getComment() != null && !dto.getComment().isBlank() 
                        ? dto.getComment() 
                        : "결재 문서 수정 후 재상신")
                .build());

        // 첫 번째 결재자에게 알림
        int firstStepOrder = newInstances.stream()
                .filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                .mapToInt(ApprovalStepInstance::getStepOrder)
                .min()
                .orElse(1);

        List<User> firstApprovers = newInstances.stream()
                .filter(s -> s.getStepOrder() == firstStepOrder && !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                .map(ApprovalStepInstance::getAssigneeUser)
                .distinct()
                .collect(Collectors.toList());

        notifyUsers("MY_TURN", firstApprovers, doc,
                "결재 요청(재상신): " + doc.getTitle(),
                String.format("%s님이 '%s' 결재를 수정하여 재상신하였습니다. 승인 처리가 필요합니다.", user.getName(), doc.getTitle()));

        // 참조자들에게 알림
        List<User> refUsers = newInstances.stream()
                .filter(s -> "REFERENCE".equalsIgnoreCase(s.getStepType()))
                .map(ApprovalStepInstance::getAssigneeUser)
                .distinct()
                .collect(Collectors.toList());

        notifyUsers("REFERENCE_TAGGED", refUsers, doc,
                "결재 문서 참조(재상신): " + doc.getTitle(),
                String.format("%s님이 재상신한 '%s' 결재 문서에 참조자로 지정되었습니다.", user.getName(), doc.getTitle()));

        return getDocumentDetail(documentId, username);
    }

    // ═══════════════════════════════════════════
    // 5. Ad-hoc 결재자 추가
    // ═══════════════════════════════════════════

    /**
     * 진행 중인 결재 문서에 동일 회사 소속의 임시(Ad-hoc) 결재자 또는 참조자를 추가합니다.
     *
     * @param documentId   결재 문서 ID
     * @param targetUserId 추가할 대상 사용자 ID
     * @param stepType     단계 유형 (APPROVAL, CONSENSUS, REFERENCE)
     * @param username     요청자 계정명
     * @return 갱신된 결재 문서 상세 DTO
     */
    @Transactional
    public ApprovalDocumentDetailDto addAdhocApprover(Long documentId, Long targetUserId, String stepType, String username) {
        User actor = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
        validateNotManufacturer(actor);

        ApprovalDocument doc = documentRepository.findById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("결재 문서를 찾을 수 없습니다. ID: " + documentId));

        if (!"PENDING".equalsIgnoreCase(doc.getStatus())) {
            throw new IllegalStateException("진행 중인 결재 문서에만 결재자를 추가할 수 있습니다.");
        }

        User targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("추가할 사용자를 찾을 수 없습니다: " + targetUserId));

        boolean onLine = doc.getSubmittedBy().getId().equals(actor.getId())
                || stepInstanceRepository.findByDocumentIdOrderByStepOrderAscIdAsc(documentId).stream()
                .anyMatch(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()) && s.getAssigneeUser().getId().equals(actor.getId()));
        if (!onLine) {
            throw new AccessDeniedException("상신자 또는 결재선의 결재자만 결재자를 추가할 수 있습니다.");
        }
        if (!validateSameCompany(actor, targetUser)) {
            throw new IllegalArgumentException("같은 회사 소속 사용자만 결재선에 추가할 수 있습니다.");
        }
        if (!"REFERENCE".equalsIgnoreCase(stepType)) {
            requireApprover(targetUser, doc.getSubmittedBy());
            // 추가하는 결재자가 마지막 단계가 된다.
            requireFinalCell(doc, targetUser, "결재자를 추가할 수 없습니다.");
        }

        List<ApprovalStepInstance> allSteps = stepInstanceRepository.findByDocumentIdOrderByStepOrderAscIdAsc(documentId);

        int order;
        if ("REFERENCE".equalsIgnoreCase(stepType)) {
            order = 0;
        } else {
            int maxOrder = allSteps.stream()
                    .filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                    .mapToInt(ApprovalStepInstance::getStepOrder)
                    .max()
                    .orElse(0);
            order = maxOrder + 1;
        }

        ApprovalStepInstance step = ApprovalStepInstance.builder()
                .document(doc)
                .stepOrder(order)
                .stepType(stepType != null ? stepType : "APPROVAL")
                .assigneeUser(targetUser)
                .isAdhoc(true)
                .status("PENDING")
                .build();

        stepInstanceRepository.save(step);

        historyLogRepository.save(ApprovalHistoryLog.builder()
                .document(doc)
                .actorUser(actor)
                .action("ADD_ADHOC")
                .detailJson(String.format("%s(%s) 추가: %s",
                        "REFERENCE".equalsIgnoreCase(stepType) ? "참조자" : "결재자",
                        stepType, targetUser.getName()))
                .build());

        return getDocumentDetail(documentId, username);
    }

    // ═══════════════════════════════════════════
    // 6. 결재함 목록 조회 (Tabs) & 읽음 상태 처리
    // ═══════════════════════════════════════════

    /**
     * 결재함 탭별 문서 목록을 기간 필터 없이 페이징 조회합니다.
     *
     * @param tab      결재함 탭 구분 (PENDING, SUBMITTED, IN_PROGRESS, COMPLETED, REJECTED, REFERENCE, PROCESSED)
     * @param username 조회 사용자 계정명
     * @param pageable 페이징 정보
     * @return 읽음 여부가 포함된 결재 문서 요약 페이지
     */
    @Transactional(readOnly = true)
    public Page<ApprovalDocumentSummaryDto> getInbox(String tab, String username, Pageable pageable) {
        return getInbox(tab, username, pageable, null, null);
    }

    /**
     * 결재함 탭별 문서 목록을 날짜 범위 조건과 함께 페이징 조회합니다.
     *
     * @param tab       결재함 탭 구분
     * @param username  조회 사용자 계정명
     * @param pageable  페이징 정보
     * @param startDate 조회 시작일(yyyy-MM-dd)
     * @param endDate   조회 종료일(yyyy-MM-dd)
     * @return 읽음 여부가 포함된 결재 문서 요약 페이지
     */
    @Transactional(readOnly = true)
    public Page<ApprovalDocumentSummaryDto> getInbox(String tab, String username, Pageable pageable, String startDate, String endDate) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
        validateNotManufacturer(user);

        String normalizedTab = tab != null ? tab.toUpperCase() : "PENDING";
        boolean hasDateFilter = (startDate != null && !startDate.isBlank()) || (endDate != null && !endDate.isBlank());
        boolean isOpenApprovalTab = "PENDING".equals(normalizedTab)
                || "INBOX".equals(normalizedTab)
                || "IN_PROGRESS".equals(normalizedTab);

        Page<ApprovalDocument> pageResult;
        if (hasDateFilter && !isOpenApprovalTab) {
            LocalDateTime startDt = LocalDateTime.of(1900, 1, 1, 0, 0, 0);
            LocalDateTime endDt = LocalDateTime.of(2999, 12, 31, 23, 59, 59);
            try {
                if (startDate != null && !startDate.isBlank()) {
                    startDt = java.time.LocalDate.parse(startDate.trim()).atStartOfDay();
                }
                if (endDate != null && !endDate.isBlank()) {
                    endDt = java.time.LocalDate.parse(endDate.trim()).atTime(23, 59, 59, 999999999);
                }
            } catch (Exception ignored) {
            }
            final LocalDateTime effectiveStart = startDt;
            final LocalDateTime effectiveEnd = endDt;
            pageResult = switch (normalizedTab) {
                case "SUBMITTED" -> documentRepository.findBySubmittedByIdAndCreatedAtBetweenOrderByCreatedAtDesc(user.getId(), effectiveStart, effectiveEnd, pageable);
                case "COMPLETED", "APPROVED" -> documentRepository.findByStatusAndCreatedAtBetweenOrderByCreatedAtDesc("APPROVED", effectiveStart, effectiveEnd, pageable);
                case "REJECTED" -> documentRepository.findByStatusAndCreatedAtBetweenOrderByCreatedAtDesc("REJECTED", effectiveStart, effectiveEnd, pageable);
                case "REFERENCE" -> documentRepository.findReferencedForUserBetween(user.getId(), effectiveStart, effectiveEnd, pageable);
                case "PROCESSED" -> documentRepository.findProcessedByAssigneeBetween(user.getId(), effectiveStart, effectiveEnd, pageable);
                default -> documentRepository.findBySubmittedByIdAndCreatedAtBetweenOrderByCreatedAtDesc(user.getId(), effectiveStart, effectiveEnd, pageable);
            };
        } else {
            pageResult = switch (normalizedTab) {
                case "PENDING", "INBOX" -> documentRepository.findPendingForAssignee(user.getId(), pageable);
                case "SUBMITTED" -> documentRepository.findBySubmittedByIdOrderByCreatedAtDesc(user.getId(), pageable);
                case "IN_PROGRESS" -> documentRepository.findByStatusOrderByCreatedAtDesc("PENDING", pageable);
                case "COMPLETED", "APPROVED" -> documentRepository.findByStatusOrderByCreatedAtDesc("APPROVED", pageable);
                case "REJECTED" -> documentRepository.findByStatusOrderByCreatedAtDesc("REJECTED", pageable);
                case "REFERENCE" -> documentRepository.findReferencedForUser(user.getId(), pageable);
                case "PROCESSED" -> documentRepository.findProcessedByAssignee(user.getId(), pageable);
                default -> documentRepository.findBySubmittedByIdOrderByCreatedAtDesc(user.getId(), pageable);
            };
        }

        List<Long> docIds = pageResult.getContent().stream().map(ApprovalDocument::getId).collect(Collectors.toList());
        Set<Long> readDocIds = docIds.isEmpty() ? Collections.emptySet()
                : readRepository.findReadDocumentIdsByUserIdAndDocumentIdIn(user.getId(), docIds);

        return pageResult.map(doc -> {
            ApprovalDocumentSummaryDto dto = toSummaryDto(doc);
            dto.setIsRead(readDocIds.contains(doc.getId()));
            return dto;
        });
    }

    /**
     * 특정 결재 문서에 대한 사용자의 읽음 이력을 기록합니다.
     *
     * @param documentId 결재 문서 ID
     * @param username   사용자 계정명
     */
    @Transactional
    public void markAsRead(Long documentId, String username) {
        if (documentId == null || username == null) return;
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) return;

        if (!readRepository.existsByDocumentIdAndUserId(documentId, user.getId())) {
            try {
                readRepository.save(ApprovalDocumentRead.builder()
                        .documentId(documentId)
                        .userId(user.getId())
                        .build());
            } catch (Exception ignored) {
                // 병렬 요청 시 유니크 제약 예외 무시
            }
        }
    }

    /**
     * 여러 결재 문서에 대한 사용자의 읽음 이력을 배치 저장합니다.
     *
     * @param documentIds 결재 문서 ID 목록
     * @param username    사용자 계정명
     */
    @Transactional
    public void markAsReadBatch(List<Long> documentIds, String username) {
        if (documentIds == null || documentIds.isEmpty() || username == null) return;
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) return;
        validateNotManufacturer(user);

        Set<Long> alreadyReadIds = readRepository.findReadDocumentIdsByUserIdAndDocumentIdIn(user.getId(), documentIds);
        List<ApprovalDocumentRead> toSave = new ArrayList<>();
        for (Long docId : documentIds) {
            if (docId != null && !alreadyReadIds.contains(docId)) {
                toSave.add(ApprovalDocumentRead.builder()
                        .documentId(docId)
                        .userId(user.getId())
                        .build());
            }
        }
        if (!toSave.isEmpty()) {
            readRepository.saveAll(toSave);
        }
    }

    /**
     * 지정된 결재함 탭의 미열람 문서를 일괄 읽음 처리합니다.
     *
     * @param boxType  결재함 탭 구분
     * @param username 사용자 계정명
     */
    @Transactional
    public void markAllAsRead(String boxType, String username) {
        if (username == null) return;
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) return;
        validateNotManufacturer(user);

        Page<ApprovalDocumentSummaryDto> pagedDocs = getInbox(boxType, username, PageRequest.of(0, 1000));
        List<Long> unreadIds = pagedDocs.getContent().stream()
                .filter(d -> !Boolean.TRUE.equals(d.getIsRead()))
                .map(ApprovalDocumentSummaryDto::getId)
                .collect(Collectors.toList());

        if (!unreadIds.isEmpty()) {
            markAsReadBatch(unreadIds, username);
        }
    }

    /**
     * 결재함 탭별 미열람(Unread) 문서 건수를 집계합니다.
     *
     * @param username 사용자 계정명
     * @return 탭별 미열람 건수 및 TOTAL 합계 맵
     */
    @Transactional(readOnly = true)
    public Map<String, Long> getUnreadCounts(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
        validateNotManufacturer(user);

        Set<Long> allReadIds = readRepository.findAllReadDocumentIdsByUserId(user.getId());
        PageRequest top200 = PageRequest.of(0, 200);

        long pendingUnread = documentRepository.findPendingForAssignee(user.getId(), top200)
                .getContent().stream().filter(d -> !allReadIds.contains(d.getId())).count();
        long submittedUnread = documentRepository.findBySubmittedByIdOrderByCreatedAtDesc(user.getId(), top200)
                .getContent().stream().filter(d -> !allReadIds.contains(d.getId())).count();
        long inProgressUnread = documentRepository.findByStatusOrderByCreatedAtDesc("PENDING", top200)
                .getContent().stream().filter(d -> !allReadIds.contains(d.getId())).count();
        long completedUnread = documentRepository.findByStatusOrderByCreatedAtDesc("APPROVED", top200)
                .getContent().stream().filter(d -> !allReadIds.contains(d.getId())).count();
        long rejectedUnread = documentRepository.findByStatusOrderByCreatedAtDesc("REJECTED", top200)
                .getContent().stream().filter(d -> !allReadIds.contains(d.getId())).count();
        long referenceUnread = documentRepository.findReferencedForUser(user.getId(), top200)
                .getContent().stream().filter(d -> !allReadIds.contains(d.getId())).count();
        long processedUnread = documentRepository.findProcessedByAssignee(user.getId(), top200)
                .getContent().stream().filter(d -> !allReadIds.contains(d.getId())).count();

        Map<String, Long> counts = new HashMap<>();
        counts.put("PENDING", pendingUnread);
        counts.put("SUBMITTED", submittedUnread);
        counts.put("IN_PROGRESS", inProgressUnread);
        counts.put("COMPLETED", completedUnread);
        counts.put("REJECTED", rejectedUnread);
        counts.put("REFERENCE", referenceUnread);
        counts.put("PROCESSED", processedUnread);
        counts.put("TOTAL", pendingUnread + submittedUnread + inProgressUnread + completedUnread + rejectedUnread + referenceUnread + processedUnread);
        return counts;
    }

    /**
     * 결재 문서의 상세 정보(결재선, 이력, 수행 가능 액션)를 조회하고 열람 이력을 갱신합니다.
     *
     * @param documentId 결재 문서 ID
     * @param username   조회 사용자 계정명
     * @return 결재 문서 상세 DTO
     * @throws AccessDeniedException 기안자/결재선 참여자/관리자가 아닌 경우(IDOR 방어)
     */
    @Transactional
    public ApprovalDocumentDetailDto getDocumentDetail(Long documentId, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
        validateNotManufacturer(user);

        ApprovalDocument doc = documentRepository.findDetailById(documentId)
                .orElseThrow(() -> new IllegalArgumentException("결재 문서를 찾을 수 없습니다. ID: " + documentId));

        List<ApprovalStepInstance> steps = stepInstanceRepository.findByDocumentIdOrderByStepOrderAscIdAsc(documentId);
        List<ApprovalHistoryLog> history = historyLogRepository.findByDocumentIdOrderByCreatedAtAsc(documentId);

        // IDOR 방어: ADMIN이 아닌 경우, 기안자 또는 결재선(결재/합의/참조) 참여자만 열람 가능
        boolean isAdminUser = RoleConstants.isSystemAdmin(user.getRole());
        if (!isAdminUser) {
            boolean isSubmitter = doc.getSubmittedBy() != null && doc.getSubmittedBy().getId().equals(user.getId());
            boolean isInApprovalLine = steps.stream().anyMatch(s -> s.getAssigneeUser() != null && s.getAssigneeUser().getId().equals(user.getId()));
            if (!isSubmitter && !isInApprovalLine) {
                throw new AccessDeniedException("해당 결재 문서에 대한 열람 권한이 없습니다.");
            }
        }

        // 1) 본인이 참조자 또는 결재자인 경우 stepInstance 읽음 일시(readAt) 갱신
        steps.stream()
                .filter(s -> s.getAssigneeUser().getId().equals(user.getId()) && s.getReadAt() == null)
                .forEach(s -> {
                    s.setReadAt(LocalDateTime.now());
                    stepInstanceRepository.save(s);
                });

        // 2) 전역 열람 이력(approval_document_reads) 기록
        markAsRead(documentId, username);

        // 현재 액션 가능 여부 판별
        boolean isDocPending = "PENDING".equalsIgnoreCase(doc.getStatus());

        int currentOrder = steps.stream()
                .filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()) && "PENDING".equalsIgnoreCase(s.getStatus()))
                .mapToInt(ApprovalStepInstance::getStepOrder)
                .min()
                .orElse(-1);

        boolean canApprove = isDocPending && steps.stream().anyMatch(s ->
                s.getStepOrder() == currentOrder
                        && s.getAssigneeUser().getId().equals(user.getId())
                        && "PENDING".equalsIgnoreCase(s.getStatus())
                        && !"REFERENCE".equalsIgnoreCase(s.getStepType())
        );

        boolean canReject = canApprove;

        boolean canRecall = isDocPending
                && doc.getSubmittedBy().getId().equals(user.getId())
                && steps.stream().filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                        .noneMatch(s -> "APPROVED".equalsIgnoreCase(s.getStatus()) || "REJECTED".equalsIgnoreCase(s.getStatus()));

        boolean canResubmit = ("RECALLED".equalsIgnoreCase(doc.getStatus()) || "REJECTED".equalsIgnoreCase(doc.getStatus()))
                && doc.getSubmittedBy().getId().equals(user.getId());

        return toDetailDto(doc, steps, history, canApprove, canReject, canRecall, canResubmit);
    }

    /**
     * 원본 레코드의 결재 상태를 볼 수 있는지 확인합니다. 제조사는 제외합니다.
     * 최신 결재 문서의 기안자·결재선 참여자이거나, 원문서가 있고 그 메뉴의 VIEW 칸이 있어야 합니다.
     */
    @Transactional(readOnly = true)
    public void checkSourceStatusReadable(String docTypeCode, Long sourceRecordId, ApprovalDocument latest, String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AccessDeniedException("인증된 사용자 정보가 필요합니다."));
        validateNotManufacturer(user);
        if (RoleConstants.isSystemAdmin(user.getRole())) return;

        if (latest != null) {
            boolean isSubmitter = latest.getSubmittedBy() != null && latest.getSubmittedBy().getId().equals(user.getId());
            if (isSubmitter || stepInstanceRepository.findByDocumentIdOrderByStepOrderAscIdAsc(latest.getId()).stream()
                    .anyMatch(s -> s.getAssigneeUser() != null && s.getAssigneeUser().getId().equals(user.getId()))) {
                return;
            }
        }

        String menuKey = null;
        boolean found = false;
        switch (docTypeCode.toUpperCase()) {
            case "MARKET_RELEASE" -> { menuKey = "quality"; found = wmsInboundRepository.existsById(sourceRecordId); }
            case "CLAIM_REPORT", "CX_CLAIM" -> { menuKey = "claims"; found = claimRepository.existsById(sourceRecordId); }
            case "PROD_AUDIT" -> { menuKey = "qualityPhotoAudit"; found = productionAuditRepository.existsById(sourceRecordId); }
            case "MFR_AUDIT" -> { menuKey = "manufacturerAudits"; found = manufacturerAuditRepository.existsById(sourceRecordId); }
            case "CONTROLLED_DOC" -> { menuKey = "controlledDocuments"; found = controlledDocumentRepository.existsById(sourceRecordId); }
            default -> { }
        }
        if (!found || !permissionService.can(menuKey, "VIEW")) {
            throw new AccessDeniedException("해당 결재 상태를 조회할 권한이 없습니다.");
        }
    }

    // ═══════════════════════════════════════════
    // Private Helpers
    // ═══════════════════════════════════════════

    /**
     * 템플릿 단계 및 사용자 지정(Ad-hoc) 결재자·합의자·참조자 정보를 기반으로 결재 단계 인스턴스를 생성합니다.
     *
     * @param doc       결재 문서 엔티티
     * @param template  적용할 결재선 템플릿 (null 가능)
     * @param dto       상신/재상신 요청 DTO
     * @param submitter 상신자 엔티티
     * @return 생성된 결재 단계 인스턴스 목록
     */
    private List<ApprovalStepInstance> createStepInstances(ApprovalDocument doc, ApprovalTemplate template,
                                                          ApprovalSubmitRequestDto dto, User submitter) {
        List<ApprovalStepInstance> instances = new ArrayList<>();
        int maxOrder = 0;

        Long submitterDeptId = positions.departmentOf(submitter).map(Department::getId).orElse(null);
        int submitterRank = positions.rankIn(submitter, submitterDeptId);

        if (template != null && template.getSteps() != null) {
            for (ApprovalTemplateStep tStep : template.getSteps()) {
                if ("REFERENCE".equalsIgnoreCase(tStep.getStepType())) {
                    User refUser = resolveStepAssignee(tStep, submitter);
                    if (refUser != null) {
                        instances.add(ApprovalStepInstance.builder()
                                .document(doc)
                                .stepOrder(0)
                                .stepType("REFERENCE")
                                .assigneeUser(refUser)
                                .isAdhoc(false)
                                .status("PENDING")
                                .build());
                    }
                } else {
                    // 상신자 자신의 직책 이하 단계는 건너뛴다(파트장 상신 → 파트장 단계 생략).
                    if (isPositionStep(tStep) && submitterRank > 0 && DepartmentPositionService.rank(stepRoleCode(tStep)) > 0
                            && java.util.Objects.equals(stepDepartmentId(tStep, submitterDeptId), submitterDeptId)
                            && DepartmentPositionService.rank(stepRoleCode(tStep)) <= submitterRank) {
                        continue;
                    }
                    User approver = resolveStepAssignee(tStep, submitter);
                    // 지정 결재자가 상신자 본인이면 단계를 조용히 빼지 않고 상신을 막는다.
                    if (approver != null && approver.getId().equals(submitter.getId())) {
                        throw new IllegalStateException("결재자를 다시 지정하세요. " + tStep.getStepOrder()
                                + "단계의 결재자가 상신자 본인이어서 상신할 수 없습니다. (결재선 관리 또는 부서 관리에서 다른 결재자를 지정)");
                    }
                    if (approver != null) {
                        int order = tStep.getStepOrder() != null ? tStep.getStepOrder() : 1;
                        if (order > maxOrder) maxOrder = order;

                        instances.add(ApprovalStepInstance.builder()
                                .document(doc)
                                .stepOrder(order)
                                .stepType(tStep.getStepType())
                                .assigneeUser(approver)
                                .isAdhoc(false)
                                .status("PENDING")
                                .build());
                    } else if (Boolean.TRUE.equals(tStep.getIsRequired())) {
                        String target = isPositionStep(tStep) ? DepartmentPositionService.label(stepRoleCode(tStep)) : "결재자";
                        throw new IllegalStateException("결재자를 지정하세요. " + tStep.getStepOrder() + "단계의 " + target
                                + "이(가) 지정되어 있지 않아 상신할 수 없습니다. (부서 관리에서 직책을 지정)");
                    }
                }
            }
        }

        // Ad-hoc 결재자 추가 (동일 회사 검증 및 제조사 배제)
        if (dto.getAdhocApproverUserIds() != null && !dto.getAdhocApproverUserIds().isEmpty()) {
            int adhocOrder = maxOrder + 1;
            for (Long uid : dto.getAdhocApproverUserIds()) {
                User adhocUser = userRepository.findById(uid).orElse(null);
                if (adhocUser != null && !isManufacturerUser(adhocUser) && validateSameCompany(submitter, adhocUser) && requireApprover(adhocUser, submitter)) {
                    instances.add(ApprovalStepInstance.builder()
                            .document(doc)
                            .stepOrder(adhocOrder++)
                            .stepType("APPROVAL")
                            .assigneeUser(adhocUser)
                            .isAdhoc(true)
                            .status("PENDING")
                            .build());
                }
            }
            maxOrder = adhocOrder - 1;
        }

        // Ad-hoc 합의자 추가 (동일 회사 검증 및 제조사 배제)
        if (dto.getAdhocConsensusUserIds() != null && !dto.getAdhocConsensusUserIds().isEmpty()) {
            int consensusOrder = maxOrder + 1;
            for (Long uid : dto.getAdhocConsensusUserIds()) {
                User adhocUser = userRepository.findById(uid).orElse(null);
                if (adhocUser != null && !isManufacturerUser(adhocUser) && validateSameCompany(submitter, adhocUser) && requireApprover(adhocUser, submitter)) {
                    instances.add(ApprovalStepInstance.builder()
                            .document(doc)
                            .stepOrder(consensusOrder++)
                            .stepType("CONSENSUS")
                            .assigneeUser(adhocUser)
                            .isAdhoc(true)
                            .status("PENDING")
                            .build());
                }
            }
        }

        // Ad-hoc 참조자 추가 (동일 회사 검증 및 제조사 배제)
        if (dto.getAdhocReferenceUserIds() != null && !dto.getAdhocReferenceUserIds().isEmpty()) {
            for (Long uid : dto.getAdhocReferenceUserIds()) {
                User adhocRef = userRepository.findById(uid).orElse(null);
                if (adhocRef != null && !isManufacturerUser(adhocRef) && validateSameCompany(submitter, adhocRef)) {
                    instances.add(ApprovalStepInstance.builder()
                            .document(doc)
                            .stepOrder(0)
                            .stepType("REFERENCE")
                            .assigneeUser(adhocRef)
                            .isAdhoc(true)
                            .status("PENDING")
                            .build());
                }
            }
        }

        // 만약 템플릿 스텝에서 승인자가 resolve되지 않았으나 사용자가 adhoc 결재자를 추가한 경우
        if (instances.stream().noneMatch(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()))) {
            if (dto.getAdhocApproverUserIds() != null && !dto.getAdhocApproverUserIds().isEmpty()) {
                int adhocOrder = 1;
                for (Long uid : dto.getAdhocApproverUserIds()) {
                    User adhocUser = userRepository.findById(uid).orElse(null);
                    if (adhocUser != null && !isManufacturerUser(adhocUser) && validateSameCompany(submitter, adhocUser) && requireApprover(adhocUser, submitter)) {
                        instances.add(ApprovalStepInstance.builder()
                                .document(doc)
                                .stepOrder(adhocOrder++)
                                .stepType("APPROVAL")
                                .assigneeUser(adhocUser)
                                .isAdhoc(true)
                                .status("PENDING")
                                .build());
                    }
                }
            }
        }

        java.util.Set<String> seen = new java.util.HashSet<>();
        instances.removeIf(s -> !seen.add(s.getStepType().toUpperCase() + ":" + s.getAssigneeUser().getId()));

        // 팀장이 상신하면 본부장이 승인한다. 그 밖에는 상신자가 선택한 경우에만 마지막 단계로 붙인다.
        boolean teamLeaderSubmits = submitterRank == DepartmentPositionService.rank(DepartmentPositionService.TEAM_LEADER);
        if (teamLeaderSubmits || Boolean.TRUE.equals(dto.getAddDivisionHead())) {
            User divisionHead = positions.head(submitterDeptId, DepartmentPositionService.DIVISION_HEAD)
                    .filter(u -> !u.getId().equals(submitter.getId()))
                    .orElseThrow(() -> new IllegalStateException(
                            "결재자를 지정하세요. 상신자 부서의 본부장이 지정되어 있지 않아 상신할 수 없습니다. (부서 관리에서 직책을 지정)"));
            // 앞 순서에 이미 있어도 마지막 단계가 되도록 옮긴다.
            instances.removeIf(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType())
                    && s.getAssigneeUser().getId().equals(divisionHead.getId()));
            int lastOrder = instances.stream().mapToInt(ApprovalStepInstance::getStepOrder).max().orElse(0);
            instances.add(ApprovalStepInstance.builder()
                    .document(doc)
                    .stepOrder(lastOrder + 1)
                    .stepType("APPROVAL")
                    .assigneeUser(divisionHead)
                    .isAdhoc(false) // 재상신 때 선택을 다시 하도록 자동 단계로 둔다
                    .status("PENDING")
                    .build());
        }

        if (instances.stream().noneMatch(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()))) {
            throw new IllegalArgumentException("유효한 결재선이 지정되지 않았습니다. [결재라인 지정]에서 결재자를 선택해 주십시오.");
        }

        return instances;
    }

    /**
     * 템플릿 단계의 결재자를 결정한다. 지정된 사용자·직책이 없으면 다른 사람으로 대신하지 않는다.
     *
     * @return 결정된 결재자 (없으면 {@code null})
     */
    private User resolveStepAssignee(ApprovalTemplateStep tStep, User submitter) {
        if ("USER".equalsIgnoreCase(tStep.getAssigneeType()) && tStep.getAssigneeUserId() != null) {
            return userRepository.findById(tStep.getAssigneeUserId())
                    .filter(u -> u.isEnabled() && !DepartmentPositionService.isAdmin(u))
                    .orElse(null);
        }
        if (isPositionStep(tStep)) {
            Long ownDeptId = positions.departmentOf(submitter).map(Department::getId).orElse(null);
            return positions.head(stepDepartmentId(tStep, ownDeptId), stepRoleCode(tStep)).orElse(null);
        }
        return null;
    }

    private String describeLine(ApprovalDocument doc) {
        if (doc.getStepInstances() == null || doc.getStepInstances().isEmpty()) {
            return "";
        }
        String version = doc.getTemplate() != null ? "v" + doc.getTemplate().getVersion() : "직접 지정";
        return "이전 결재선(" + version + "): " + doc.getStepInstances().stream()
                .sorted(java.util.Comparator.comparing(ApprovalStepInstance::getStepOrder))
                .map(s -> s.getStepOrder() + "단계 " + s.getStepType() + " " + s.getAssigneeUser().getName()
                        + "(" + s.getAssigneeUser().getUsername() + ") " + s.getStatus()
                        + (s.getProcessedAt() != null ? " " + s.getProcessedAt().withNano(0) : "")
                        + (s.getComment() != null && !s.getComment().isBlank() ? " \"" + s.getComment() + "\"" : ""))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    /** 최종 승인 때 업무 상태를 바꾸는 문서 유형과, 그때 필요한 칸. */
    private static final Map<String, String> SUBMIT_PERMISSIONS = Map.of(
            "MARKET_RELEASE", "APPROVAL_MARKET_RELEASE_ENABLE",
            "CLAIM_REPORT", "APPROVAL_CLAIM_ENABLE",
            "PROD_AUDIT", "APPROVAL_PROD_AUDIT_ENABLE",
            "MFR_AUDIT", "APPROVAL_MFG_AUDIT_ENABLE");

    /** 화면의 상신 버튼과 같은 조건. 시장출하는 marketRelease 수정 칸도 인정한다. */
    private void requireSubmitPermission(User user, ApprovalDocType docType) {
        String key = docType == null ? null : SUBMIT_PERMISSIONS.get(docType.getCode().toUpperCase());
        if (key == null || com.example.ims.config.RoleConstants.isSystemAdmin(user.getRole())) {
            return;
        }
        if ("APPROVAL_MARKET_RELEASE_ENABLE".equals(key) && permissionService.userCan(user, "marketRelease", "EDIT")) {
            return;
        }
        String permissions = permissionService.effectivePermissions(user).allowedPermissions();
        if (permissions == null || !permissions.contains("\"" + key + "\"")) {
            throw new org.springframework.security.access.AccessDeniedException("이 문서를 상신할 권한이 없습니다.");
        }
    }

    private record FinalCell(String menuKey, String action, String label) {
    }

    private static final Map<String, FinalCell> FINAL_CELLS = Map.of(
            "MARKET_RELEASE", new FinalCell("quality", "APPROVE", "입고 품질 관리 - 승인"),
            "CLAIM_REPORT", new FinalCell("claims", "EDIT", "클레임 조회 및 입력 - 수정"),
            "PROD_AUDIT", new FinalCell("qualityPhotoAudit", "EDIT", "신제품 생산감리 (사진감리) - 수정"),
            "MFR_AUDIT", new FinalCell("manufacturerAudits", "EDIT", "제조사 Audit 관리 - 수정"),
            "CONTROLLED_DOC", new FinalCell("controlledDocuments", "EDIT", "통제문서 및 개정관리 (DMS) - 수정"));

    /** 마지막 단계의 결재자는 누구든 마지막 승인자가 될 수 있으므로 모두 확인한다. */
    private void requireFinalApprovers(ApprovalDocument doc, List<ApprovalStepInstance> steps) {
        List<ApprovalStepInstance> line = steps.stream()
                .filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()))
                .toList();
        int lastOrder = line.stream().mapToInt(ApprovalStepInstance::getStepOrder).max().orElse(0);
        line.stream().filter(s -> s.getStepOrder() == lastOrder)
                .forEach(s -> requireFinalCell(doc, s.getAssigneeUser(), "상신할 수 없습니다."));
    }

    private void requireFinalCell(ApprovalDocument doc, User approver, String refusal) {
        if (doc.getSourceRecordId() == null || doc.getDocType() == null) {
            return;
        }
        FinalCell cell = FINAL_CELLS.get(doc.getDocType().getCode().toUpperCase());
        if (cell != null && !permissionService.userCan(approver, cell.menuKey(), cell.action())) {
            throw new IllegalStateException(String.format("최종 결재자 '%s'에게 '%s' 권한이 없어 %s",
                    approver.getName(), cell.label(), refusal));
        }
    }

    private boolean requireApprover(User approver, User submitter) {
        if (approver.getId().equals(submitter.getId())) {
            throw new IllegalArgumentException("본인은 결재자로 지정할 수 없습니다. 결재자를 지정하세요.");
        }
        if (!approver.isEnabled() || DepartmentPositionService.isAdmin(approver)) {
            throw new IllegalArgumentException("비활성 계정과 시스템 관리자는 결재자로 지정할 수 없습니다: " + approver.getName());
        }
        return true;
    }

    private boolean isPositionStep(ApprovalTemplateStep tStep) {
        return "SUBMITTER_MANAGER".equalsIgnoreCase(tStep.getAssigneeType()) || "ROLE".equalsIgnoreCase(tStep.getAssigneeType());
    }

    private String stepRoleCode(ApprovalTemplateStep tStep) {
        return tStep.getAssigneeRole() != null ? tStep.getAssigneeRole() : DepartmentPositionService.TEAM_LEADER;
    }

    private Long stepDepartmentId(ApprovalTemplateStep tStep, Long submitterDeptId) {
        return tStep.getAssigneeDepartmentId() != null ? tStep.getAssigneeDepartmentId() : submitterDeptId;
    }

    /** 상신 화면의 "본부장 결재 추가" 선택 가능 여부. */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getDivisionHead(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("사용자를 찾을 수 없습니다: " + username));
        return positions.departmentOf(user)
                .flatMap(d -> positions.head(d.getId(), DepartmentPositionService.DIVISION_HEAD))
                .filter(u -> !u.getId().equals(user.getId()))
                .<java.util.Map<String, Object>>map(u -> java.util.Map.of("assigned", true, "name", String.valueOf(u.getName())))
                .orElse(java.util.Map.of("assigned", false));
    }

    private boolean isManufacturerUser(User user) {
        return user != null && ManufacturerScope.isManufacturer(user);
    }

    private void validateNotManufacturer(User user) {
        if (user == null) {
            throw new AccessDeniedException("인증된 사용자 정보가 필요합니다.");
        }
        if (isManufacturerUser(user)) {
            throw new AccessDeniedException("협력업체(제조사) 계정은 사내 전자결재 시스템에 접근할 수 없습니다.");
        }
    }

    private boolean validateSameCompany(User user1, User user2) {
        String comp1 = user1.getCompanyName() != null ? user1.getCompanyName().trim() : "";
        String comp2 = user2.getCompanyName() != null ? user2.getCompanyName().trim() : "";
        return comp1.equalsIgnoreCase(comp2);
    }

    /**
     * 알림 규칙에 따라 대상 사용자들에게 인앱 알림 및 이메일을 발송합니다.
     *
     * @param eventType  알림 이벤트 유형 (MY_TURN, REFERENCE_TAGGED, APPROVED, REJECTED 등)
     * @param recipients 수신 대상 사용자 목록
     * @param doc        결재 문서 엔티티
     * @param title      알림 제목
     * @param message    알림 본문
     */
    private void notifyUsers(String eventType, List<User> recipients, ApprovalDocument doc, String title, String message) {
        if (recipients == null || recipients.isEmpty()) return;

        List<NotificationRule> rules = notificationRuleRepository.findByEventTypeAndIsActiveTrue(eventType);
        boolean inAppActive = rules.stream().anyMatch(r -> "IN_APP".equalsIgnoreCase(r.getChannel()));
        boolean emailActive = rules.stream().anyMatch(r -> "EMAIL".equalsIgnoreCase(r.getChannel()));

        String linkUrl = "/approvals?docId=" + doc.getId();

        for (User u : recipients) {
            if (inAppActive && u.getUsername() != null) {
                try {
                    notificationService.createNotification(
                            title, message, "APPROVAL_" + eventType,
                            u.getUsername(), u.getRole(), u.getCompanyName(), linkUrl
                    );
                } catch (Exception e) {
                    log.error("결재 인앱 알림 발송 실패 (user: {}): {}", u.getUsername(), e.getMessage());
                }
            }

            if (emailActive && u.getEmail() != null && !u.getEmail().isBlank()) {
                try {
                    emailService.sendCustomEmailAsync(u.getEmail(), "[QMS 전자결재] " + title,
                            String.format("<html><body><div style='padding:20px; font-family:sans-serif;'>" +
                                    "<h3>%s</h3><p>%s</p>" +
                                    "<p style='margin-top:20px;'><a href='%s' style='background:#003366;color:#fff;padding:10px 20px;text-decoration:none;border-radius:4px;'>결재 문서 바로가기</a></p>" +
                                    "</div></body></html>", title, message, linkUrl));
                } catch (Exception e) {
                    log.error("결재 이메일 발송 실패 (email: {}): {}", com.example.ims.util.EmailMask.mask(u.getEmail()), com.example.ims.util.EmailMask.mask(e.getMessage()));
                }
            }
        }
    }

    private ApprovalDocumentSummaryDto toSummaryDto(ApprovalDocument doc) {
        List<ApprovalStepInstance> steps = doc.getStepInstances() != null ? doc.getStepInstances() : List.of();

        int currentOrder = steps.stream()
                .filter(s -> !"REFERENCE".equalsIgnoreCase(s.getStepType()) && "PENDING".equalsIgnoreCase(s.getStatus()))
                .mapToInt(ApprovalStepInstance::getStepOrder)
                .min()
                .orElse(0);

        List<String> currentAssignees = steps.stream()
                .filter(s -> s.getStepOrder() == currentOrder && "PENDING".equalsIgnoreCase(s.getStatus()))
                .map(s -> s.getAssigneeUser() != null ? s.getAssigneeUser().getName() : "")
                .filter(name -> !name.isBlank())
                .collect(Collectors.toList());

        String resolvedRefType = (doc.getReferenceType() != null && !doc.getReferenceType().isBlank())
                ? doc.getReferenceType()
                : (doc.getDocType() != null && doc.getSourceRecordId() != null ? doc.getDocType().getCode() : null);
        Long resolvedRefId = doc.getReferenceId() != null ? doc.getReferenceId() : doc.getSourceRecordId();

        return ApprovalDocumentSummaryDto.builder()
                .id(doc.getId())
                .docTypeId(doc.getDocType() != null ? doc.getDocType().getId() : null)
                .docTypeCode(doc.getDocType() != null ? doc.getDocType().getCode() : null)
                .docTypeName(doc.getDocType() != null ? doc.getDocType().getName() : null)
                .sourceRecordId(doc.getSourceRecordId())
                .referenceType(resolvedRefType)
                .referenceId(resolvedRefId)
                .title(doc.getTitle())
                .status(doc.getStatus())
                .submittedById(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getId() : null)
                .submittedByUsername(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getUsername() : null)
                .submittedByName(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getName() : null)
                .submittedByCompanyName(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getCompanyName() : null)
                .submittedAt(doc.getSubmittedAt())
                .completedAt(doc.getCompletedAt())
                .parentDocumentId(doc.getParentDocumentId())
                .createdAt(doc.getCreatedAt())
                .currentStepOrder(currentOrder)
                .currentAssigneeNames(currentAssignees)
                .build();
    }

    private ApprovalDocumentDetailDto toDetailDto(ApprovalDocument doc, List<ApprovalStepInstance> steps,
                                                  List<ApprovalHistoryLog> history,
                                                  boolean canApprove, boolean canReject, boolean canRecall,
                                                  boolean canResubmit) {
        List<ApprovalStepInstanceDto> stepDtos = steps.stream().map(s -> ApprovalStepInstanceDto.builder()
                .id(s.getId())
                .documentId(doc.getId())
                .stepOrder(s.getStepOrder())
                .stepType(s.getStepType())
                .assigneeUserId(s.getAssigneeUser() != null ? s.getAssigneeUser().getId() : null)
                .assigneeUsername(s.getAssigneeUser() != null ? s.getAssigneeUser().getUsername() : null)
                .assigneeUserName(s.getAssigneeUser() != null ? s.getAssigneeUser().getName() : null)
                .assigneeDepartment(s.getAssigneeUser() != null ? s.getAssigneeUser().getDepartment() : null)
                .assigneePosition(s.getAssigneeUser() != null ? s.getAssigneeUser().getPosition() : null)
                .assigneeCompanyName(s.getAssigneeUser() != null ? s.getAssigneeUser().getCompanyName() : null)
                .isAdhoc(s.getIsAdhoc())
                .status(s.getStatus())
                .comment(s.getComment())
                .processedAt(s.getProcessedAt())
                .readAt(s.getReadAt())
                .build()
        ).collect(Collectors.toList());

        List<ApprovalHistoryLogDto> historyDtos = history.stream().map(h -> ApprovalHistoryLogDto.builder()
                .id(h.getId())
                .documentId(doc.getId())
                .actorUserId(h.getActorUser() != null ? h.getActorUser().getId() : null)
                .actorUsername(h.getActorUser() != null ? h.getActorUser().getUsername() : null)
                .actorUserName(h.getActorUser() != null ? h.getActorUser().getName() : null)
                .action(h.getAction())
                .detailJson(h.getDetailJson())
                .createdAt(h.getCreatedAt())
                .build()
        ).collect(Collectors.toList());

        String resolvedRefType = (doc.getReferenceType() != null && !doc.getReferenceType().isBlank())
                ? doc.getReferenceType()
                : (doc.getDocType() != null && doc.getSourceRecordId() != null ? doc.getDocType().getCode() : null);
        Long resolvedRefId = doc.getReferenceId() != null ? doc.getReferenceId() : doc.getSourceRecordId();

        Map<String, Object> sourceMetadata = null;
        if (resolvedRefId != null && ("PROD_AUDIT".equalsIgnoreCase(resolvedRefType) || "PRODUCTION_AUDIT".equalsIgnoreCase(resolvedRefType))) {
            sourceMetadata = productionAuditRepository.findById(resolvedRefId)
                    .map(audit -> {
                        Map<String, Object> meta = new LinkedHashMap<>();
                        meta.put("id", audit.getId());
                        meta.put("itemCode", audit.getItemCode());
                        meta.put("productName", audit.getProductName());
                        meta.put("manufacturerName", audit.getManufacturerName());
                        meta.put("productionDate", audit.getProductionDate() != null ? audit.getProductionDate().toString() : null);
                        meta.put("status", audit.getStatus());
                        meta.put("containerImages", audit.getContainerImages());
                        meta.put("boxImages", audit.getBoxImages());
                        meta.put("inboxImages", audit.getInboxImages());
                        meta.put("outboxImages", audit.getOutboxImages());
                        meta.put("palletImages", audit.getPalletImages());
                        meta.put("loadImages", audit.getLoadImages());
                        return meta;
                    })
                    .orElse(null);
        }

        return ApprovalDocumentDetailDto.builder()
                .id(doc.getId())
                .docTypeId(doc.getDocType() != null ? doc.getDocType().getId() : null)
                .docTypeCode(doc.getDocType() != null ? doc.getDocType().getCode() : null)
                .docTypeName(doc.getDocType() != null ? doc.getDocType().getName() : null)
                .sourceRecordId(doc.getSourceRecordId())
                .referenceType(resolvedRefType)
                .referenceId(resolvedRefId)
                .sourceMetadata(sourceMetadata)
                .templateId(doc.getTemplate() != null ? doc.getTemplate().getId() : null)
                .title(doc.getTitle())
                .content(doc.getContent())
                .retentionPeriod(doc.getRetentionPeriod())
                .status(doc.getStatus())
                .submittedById(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getId() : null)
                .submittedByUsername(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getUsername() : null)
                .submittedByName(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getName() : null)
                .submittedByDepartment(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getDepartment() : null)
                .submittedByCompanyName(doc.getSubmittedBy() != null ? doc.getSubmittedBy().getCompanyName() : null)
                .submittedAt(doc.getSubmittedAt())
                .completedAt(doc.getCompletedAt())
                .parentDocumentId(doc.getParentDocumentId())
                .createdAt(doc.getCreatedAt())
                .steps(stepDtos)
                .historyLogs(historyDtos)
                .canApprove(canApprove)
                .canReject(canReject)
                .canRecall(canRecall)
                .canResubmit(canResubmit)
                .build();
    }
}
