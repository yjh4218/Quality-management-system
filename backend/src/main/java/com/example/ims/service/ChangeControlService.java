package com.example.ims.service;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.repository.ChangeActionItemRepository;
import com.example.ims.repository.ChangeRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 변경관리(Change Control) 통합 비즈니스 로직을 처리하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * ISO 13485:2016 §7.3.9, ISO 22716:2007 §11, 21 CFR 820.70 규정에 따라
 * 변경요청(CR) 접수, 영향평가, CCB 심의, 실행 조치과제, 효과성 평가 및 KPI 집계를 관리합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>변경요청서(ChangeRequest) 검색/페이징, 생성({@code CR-yyyyMM-001}), 수정, 상태 전이 및 소프트 삭제</li>
 *   <li>변경통제위원회(CCB) 심의 결과 기록 및 판정에 따른 자동 상태 전이</li>
 *   <li>변경 실행 조치과제(ChangeActionItem) 등록·수정·소프트 삭제</li>
 *   <li>변경관리 6대 KPI 및 분류별 분포 통계 집계</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>클래스 레벨 {@code @Transactional(readOnly = true)} 기본 적용, 변경 메서드만 {@code @Transactional} 오버라이드</li>
 *   <li>모든 변경관리 상태 전이 및 수정 내역은 {@link AuditLogService}에 감사 로그 기록</li>
 *   <li>{@code generateNextChangeNumber()}는 {@code synchronized}로 채번 중복 방지</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link ChangeRequestRepository}, {@link ChangeActionItemRepository}, {@link AuditLogService}</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChangeControlService {

    private final ChangeRequestRepository changeRequestRepository;
    private final ChangeActionItemRepository changeActionItemRepository;
    private final AuditLogService auditLogService;

    // =========================================================================
    // 1. 변경요청서 (Change Request) CRUD & 검색
    // =========================================================================

    private LocalDate parseFlexibleDate(String raw, LocalDate fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String trimmed = raw.trim();
        if (trimmed.length() >= 10) {
            trimmed = trimmed.substring(0, 10);
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (Exception e) {
            return fallback;
        }
    }

    private Page<ChangeRequestResponse> queryChangeRequestsSpec(
            String keyword, ChangeCategory category, ChangeUrgency urgency, ChangeStatus status,
            LocalDate startDate, LocalDate endDate, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.max(1, size), Sort.by(Sort.Direction.DESC, "id"));
        String cleanedKeyword = (keyword != null && !keyword.trim().isEmpty()) ? keyword.trim().toLowerCase() : null;

        Specification<ChangeRequest> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isFalse(root.get("isDeleted")));

            if (cleanedKeyword != null) {
                String pattern = "%" + cleanedKeyword + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("changeNumber"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("title"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("initiatorName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("department"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("targetItemName"), "")), pattern)
                ));
            }
            if (category != null) predicates.add(cb.equal(root.get("category"), category));
            if (urgency != null) predicates.add(cb.equal(root.get("urgency"), urgency));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));

            if (startDate != null && endDate != null) {
                LocalDateTime startDt = startDate.atStartOfDay();
                LocalDateTime endDt = endDate.atTime(23, 59, 59, 999999999);
                predicates.add(cb.or(
                        cb.and(cb.isNotNull(root.get("requestDate")), cb.between(root.get("requestDate"), startDate, endDate)),
                        cb.and(cb.isNull(root.get("requestDate")), cb.between(root.get("createdAt"), startDt, endDt))
                ));
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };

        return changeRequestRepository.findAll(spec, pageable).map(ChangeRequestResponse::fromEntity);
    }

    /**
     * 키워드, 분류, 긴급도, 상태 조건으로 변경요청 목록을 페이징 조회합니다.
     *
     * @param keyword  검색 키워드
     * @param category 변경 분류
     * @param urgency  긴급도
     * @param status   진행 상태
     * @param page     페이지 번호 (0-based)
     * @param size     페이지 크기
     * @return 페이징된 변경요청 응답 목록
     */
    public Page<ChangeRequestResponse> getChangeRequests(
            String keyword, ChangeCategory category, ChangeUrgency urgency, ChangeStatus status, int page, int size) {
        return queryChangeRequestsSpec(keyword, category, urgency, status, null, null, page, size);
    }

    /**
     * 키워드, 분류, 긴급도, 상태 및 날짜 범위 조건으로 변경요청 목록을 페이징 조회합니다.
     *
     * @param keyword   검색 키워드
     * @param category  변경 분류
     * @param urgency   긴급도
     * @param status    진행 상태
     * @param startDate 조회 시작일
     * @param endDate   조회 종료일
     * @param page      페이지 번호
     * @param size      페이지 크기
     * @return 페이징된 변경요청 응답 목록
     */
    public Page<ChangeRequestResponse> getChangeRequests(
            String keyword, ChangeCategory category, ChangeUrgency urgency, ChangeStatus status,
            String startDate, String endDate, int page, int size) {
        if ((startDate == null || startDate.isBlank()) && (endDate == null || endDate.isBlank())) {
            return getChangeRequests(keyword, category, urgency, status, page, size);
        }
        LocalDate start = parseFlexibleDate(startDate, LocalDate.of(1900, 1, 1));
        LocalDate end = parseFlexibleDate(endDate, LocalDate.of(2999, 12, 31));
        return queryChangeRequestsSpec(keyword, category, urgency, status, start, end, page, size);
    }

    /**
     * ID로 변경요청 상세 정보를 조회합니다.
     *
     * @param id 변경요청 ID
     * @return 변경요청 응답 DTO
     */
    public ChangeRequestResponse getChangeRequestById(Long id) {
        ChangeRequest cr = findChangeRequestOrThrow(id);
        return ChangeRequestResponse.fromEntity(cr);
    }

    /**
     * 신규 변경요청서를 등록하고 감사 로그를 기록합니다.
     *
     * @param dto      변경요청 생성 DTO
     * @param username 등록자 계정명
     * @return 생성된 변경요청 응답 DTO
     */
    @Transactional
    public ChangeRequestResponse createChangeRequest(ChangeRequestRequest dto, String username) {
        String changeNumber = dto.getChangeNumber();
        if (changeNumber == null || changeNumber.trim().isEmpty()) {
            changeNumber = generateNextChangeNumber();
        } else if (changeRequestRepository.existsByChangeNumberAndIsDeletedFalse(changeNumber.trim())) {
            throw new IllegalArgumentException("이미 사용 중인 변경 관리번호입니다: " + changeNumber);
        }

        ChangeRequest entity = ChangeRequest.builder()
                .changeNumber(changeNumber.trim())
                .title(dto.getTitle())
                .category(dto.getCategory() != null ? dto.getCategory() : ChangeCategory.PRODUCT)
                .urgency(dto.getUrgency() != null ? dto.getUrgency() : ChangeUrgency.STANDARD)
                .status(dto.getStatus() != null ? dto.getStatus() : ChangeStatus.DRAFT)
                .targetItemName(dto.getTargetItemName())
                .itemCode(dto.getItemCode())
                .initiatorName(dto.getInitiatorName())
                .department(dto.getDepartment())
                .requestDate(dto.getRequestDate() != null ? dto.getRequestDate() : LocalDate.now())
                .targetCompletionDate(dto.getTargetCompletionDate())
                .actualCompletionDate(dto.getActualCompletionDate())
                .changeReason(dto.getChangeReason())
                .currentState(dto.getCurrentState())
                .proposedChange(dto.getProposedChange())
                .regulatoryImpact(dto.getRegulatoryImpact())
                .regulatoryDetails(dto.getRegulatoryDetails())
                .qualitySafetyImpact(dto.getQualitySafetyImpact())
                .qualityDetails(dto.getQualityDetails())
                .validationRequired(dto.getValidationRequired())
                .validationDetails(dto.getValidationDetails())
                .riskAssessmentId(dto.getRiskAssessmentId())
                .riskAssessmentCode(dto.getRiskAssessmentCode())
                .dmsDocumentId(dto.getDmsDocumentId())
                .dmsDocumentNumber(dto.getDmsDocumentNumber())
                .designProjectId(dto.getDesignProjectId())
                .designProjectCode(dto.getDesignProjectCode())
                .effectivenessRequired(dto.getEffectivenessRequired())
                .effectivenessDueDate(dto.getEffectivenessDueDate())
                .effectivenessStatus(EffectivenessStatus.PENDING)
                .isDeleted(false)
                .createdBy(username)
                .updatedBy(username)
                .build();

        ChangeRequest saved = changeRequestRepository.save(entity);
        auditLogService.logAction(username, "CREATE", "CHANGE_REQUEST: " + saved.getChangeNumber(),
                "신규 변경요청 등록: " + saved.getTitle());
        log.info("[CHANGE CONTROL] New Change Request Created: {} by {}", saved.getChangeNumber(), username);
        return ChangeRequestResponse.fromEntity(saved);
    }

    /**
     * 기존 변경요청서의 내용, 영향평가 및 추적성 연계를 수정합니다.
     *
     * @param id       변경요청 ID
     * @param dto      수정 요청 DTO
     * @param username 수정자 계정명
     * @return 수정된 변경요청 응답 DTO
     */
    @Transactional
    public ChangeRequestResponse updateChangeRequest(Long id, ChangeRequestRequest dto, String username) {
        ChangeRequest entity = findChangeRequestOrThrow(id);

        entity.setTitle(dto.getTitle());
        if (dto.getCategory() != null) entity.setCategory(dto.getCategory());
        if (dto.getUrgency() != null) entity.setUrgency(dto.getUrgency());
        if (dto.getStatus() != null) entity.setStatus(dto.getStatus());
        entity.setTargetItemName(dto.getTargetItemName());
        entity.setItemCode(dto.getItemCode());
        entity.setInitiatorName(dto.getInitiatorName());
        entity.setDepartment(dto.getDepartment());
        if (dto.getRequestDate() != null) entity.setRequestDate(dto.getRequestDate());
        entity.setTargetCompletionDate(dto.getTargetCompletionDate());
        entity.setActualCompletionDate(dto.getActualCompletionDate());
        entity.setChangeReason(dto.getChangeReason());
        entity.setCurrentState(dto.getCurrentState());
        entity.setProposedChange(dto.getProposedChange());

        // 영향평가 갱신
        entity.setRegulatoryImpact(dto.getRegulatoryImpact());
        entity.setRegulatoryDetails(dto.getRegulatoryDetails());
        entity.setQualitySafetyImpact(dto.getQualitySafetyImpact());
        entity.setQualityDetails(dto.getQualityDetails());
        entity.setValidationRequired(dto.getValidationRequired());
        entity.setValidationDetails(dto.getValidationDetails());

        // 양방향 추적성 갱신
        entity.setRiskAssessmentId(dto.getRiskAssessmentId());
        entity.setRiskAssessmentCode(dto.getRiskAssessmentCode());
        entity.setDmsDocumentId(dto.getDmsDocumentId());
        entity.setDmsDocumentNumber(dto.getDmsDocumentNumber());
        entity.setDesignProjectId(dto.getDesignProjectId());
        entity.setDesignProjectCode(dto.getDesignProjectCode());

        entity.setEffectivenessRequired(dto.getEffectivenessRequired());
        entity.setEffectivenessDueDate(dto.getEffectivenessDueDate());
        entity.setUpdatedBy(username);

        auditLogService.logAction(username, "UPDATE", "CHANGE_REQUEST: " + entity.getChangeNumber(),
                "변경요청 수정: " + entity.getTitle());
        return ChangeRequestResponse.fromEntity(entity);
    }

    /**
     * 변경요청서를 소프트 삭제합니다.
     *
     * @param id       변경요청 ID
     * @param username 삭제자 계정명
     */
    @Transactional
    public void deleteChangeRequest(Long id, String username) {
        ChangeRequest entity = findChangeRequestOrThrow(id);
        entity.setIsDeleted(true);
        entity.setDeletedAt(LocalDateTime.now());
        entity.setUpdatedBy(username);

        auditLogService.logAction(username, "DELETE", "CHANGE_REQUEST: " + entity.getChangeNumber(),
                "변경요청 소프트 삭제: " + entity.getTitle());
        log.warn("[CHANGE CONTROL] Change Request Soft Deleted: {} by {}", entity.getChangeNumber(), username);
    }

    /**
     * 변경요청서의 상태를 지정된 다음 단계로 전이합니다.
     *
     * @param id         변경요청 ID
     * @param nextStatus 전이할 상태
     * @param username   작업자 계정명
     * @return 갱신된 변경요청 응답 DTO
     */
    @Transactional
    public ChangeRequestResponse transitionStatus(Long id, ChangeStatus nextStatus, String username) {
        ChangeRequest entity = findChangeRequestOrThrow(id);
        ChangeStatus prev = entity.getStatus();
        entity.setStatus(nextStatus);
        entity.setUpdatedBy(username);

        if (nextStatus == ChangeStatus.CLOSED && entity.getActualCompletionDate() == null) {
            entity.setActualCompletionDate(LocalDate.now());
        }

        auditLogService.logAction(username, "TRANSITION", "CHANGE_REQUEST: " + entity.getChangeNumber(),
                String.format("상태 전이: %s -> %s", prev, nextStatus));
        return ChangeRequestResponse.fromEntity(entity);
    }

    // =========================================================================
    // 2. CCB 심의 및 효과성 평가
    // =========================================================================

    /**
     * CCB 심의 결과를 기록하고 판정에 따라 변경요청 상태를 자동 전이합니다.
     *
     * @param id       변경요청 ID
     * @param dto      CCB 심의 요청 DTO
     * @param username 심의 기록자 계정명
     * @return 갱신된 변경요청 응답 DTO
     */
    @Transactional
    public ChangeRequestResponse reviewCcb(Long id, CcbReviewRequest dto, String username) {
        ChangeRequest entity = findChangeRequestOrThrow(id);

        entity.setCcbReviewDate(dto.getCcbReviewDate());
        entity.setCcbAttendees(dto.getCcbAttendees());
        entity.setCcbSummary(dto.getCcbSummary());
        entity.setCcbDecision(dto.getCcbDecision());
        entity.setCcbConditions(dto.getCcbConditions());

        // 판정에 따른 상태 자동 전이
        if (dto.getCcbDecision() == CcbDecision.APPROVED || dto.getCcbDecision() == CcbDecision.CONDITIONALLY_APPROVED) {
            entity.setStatus(ChangeStatus.APPROVED);
        } else if (dto.getCcbDecision() == CcbDecision.REJECTED) {
            entity.setStatus(ChangeStatus.REJECTED);
        } else if (dto.getCcbDecision() == CcbDecision.MORE_INFO_REQUIRED) {
            entity.setStatus(ChangeStatus.IMPACT_ASSESSING);
        }
        entity.setUpdatedBy(username);

        auditLogService.logAction(username, "CCB_REVIEW", "CHANGE_REQUEST: " + entity.getChangeNumber(),
                String.format("CCB 심의 판정: %s", dto.getCcbDecision()));
        return ChangeRequestResponse.fromEntity(entity);
    }

    /**
     * 변경 실행 후 효과성 평가 결과를 기록하고, EFFECTIVE 판정 시 변경을 종결합니다.
     *
     * @param id       변경요청 ID
     * @param dto      효과성 평가 요청 DTO
     * @param username 평가 기록자 계정명
     * @return 갱신된 변경요청 응답 DTO
     */
    @Transactional
    public ChangeRequestResponse evaluateEffectiveness(Long id, ChangeEffectivenessRequest dto, String username) {
        ChangeRequest entity = findChangeRequestOrThrow(id);

        entity.setEffectivenessEvalDate(dto.getEffectivenessEvalDate());
        entity.setEffectivenessStatus(dto.getEffectivenessStatus());
        entity.setEffectivenessSummary(dto.getEffectivenessSummary());
        entity.setEvaluatorName(dto.getEvaluatorName());

        if (dto.getEffectivenessStatus() == EffectivenessStatus.EFFECTIVE) {
            entity.setStatus(ChangeStatus.CLOSED);
            if (entity.getActualCompletionDate() == null) {
                entity.setActualCompletionDate(LocalDate.now());
            }
        }
        entity.setUpdatedBy(username);

        auditLogService.logAction(username, "EFFECTIVENESS_EVAL", "CHANGE_REQUEST: " + entity.getChangeNumber(),
                String.format("효과성 평가 결과: %s", dto.getEffectivenessStatus()));
        return ChangeRequestResponse.fromEntity(entity);
    }

    // =========================================================================
    // 3. 실행 조치과제 (Change Action Items)
    // =========================================================================

    /**
     * 특정 변경요청에 속한 실행 조치과제 목록을 순서대로 조회합니다.
     *
     * @param changeRequestId 변경요청 ID
     * @return 조치과제 응답 DTO 목록
     */
    public List<ChangeActionItemResponse> getActionItems(Long changeRequestId) {
        findChangeRequestOrThrow(changeRequestId);
        return changeActionItemRepository.findByChangeRequestIdAndIsDeletedFalseOrderByActionOrderAsc(changeRequestId)
                .stream()
                .map(ChangeActionItemResponse::fromEntity)
                .toList();
    }

    /**
     * 변경요청에 신규 실행 조치과제를 추가합니다.
     *
     * @param changeRequestId 변경요청 ID
     * @param dto             조치과제 생성 DTO
     * @param username        등록자 계정명
     * @return 생성된 조치과제 응답 DTO
     */
    @Transactional
    public ChangeActionItemResponse addActionItem(Long changeRequestId, ChangeActionItemRequest dto, String username) {
        ChangeRequest cr = findChangeRequestOrThrow(changeRequestId);
        long currentCount = changeActionItemRepository.countByChangeRequestIdAndIsDeletedFalse(changeRequestId);

        ChangeActionItem item = ChangeActionItem.builder()
                .changeRequest(cr)
                .actionOrder(dto.getActionOrder() != null ? dto.getActionOrder() : (int) (currentCount + 1))
                .actionTitle(dto.getActionTitle())
                .actionDetails(dto.getActionDetails())
                .assignedPerson(dto.getAssignedPerson())
                .assignedDepartment(dto.getAssignedDepartment())
                .dueDate(dto.getDueDate())
                .completionDate(dto.getCompletionDate())
                .status(dto.getStatus() != null ? dto.getStatus() : "PENDING")
                .evidenceDocUrl(dto.getEvidenceDocUrl())
                .verificationNotes(dto.getVerificationNotes())
                .isDeleted(false)
                .createdBy(username)
                .updatedBy(username)
                .build();

        ChangeActionItem saved = changeActionItemRepository.save(item);
        auditLogService.logAction(username, "CREATE", "CHANGE_ACTION_ITEM: " + saved.getId(),
                "조치항목 등록: " + saved.getActionTitle() + " (CR: " + cr.getChangeNumber() + ")");
        return ChangeActionItemResponse.fromEntity(saved);
    }

    /**
     * 변경 실행 조치과제 정보를 수정합니다.
     *
     * @param changeRequestId 변경요청 ID
     * @param itemId          조치과제 ID
     * @param dto             수정 요청 DTO
     * @param username        수정자 계정명
     * @return 수정된 조치과제 응답 DTO
     */
    @Transactional
    public ChangeActionItemResponse updateActionItem(Long changeRequestId, Long itemId, ChangeActionItemRequest dto, String username) {
        findChangeRequestOrThrow(changeRequestId);
        ChangeActionItem item = findActionItemOrThrow(itemId);

        if (dto.getActionOrder() != null) item.setActionOrder(dto.getActionOrder());
        item.setActionTitle(dto.getActionTitle());
        item.setActionDetails(dto.getActionDetails());
        item.setAssignedPerson(dto.getAssignedPerson());
        item.setAssignedDepartment(dto.getAssignedDepartment());
        if (dto.getDueDate() != null) item.setDueDate(dto.getDueDate());
        item.setCompletionDate(dto.getCompletionDate());
        if (dto.getStatus() != null) item.setStatus(dto.getStatus());
        item.setEvidenceDocUrl(dto.getEvidenceDocUrl());
        item.setVerificationNotes(dto.getVerificationNotes());
        item.setUpdatedBy(username);

        auditLogService.logAction(username, "UPDATE", "CHANGE_ACTION_ITEM: " + item.getId(),
                "조치항목 수정: " + item.getActionTitle());
        return ChangeActionItemResponse.fromEntity(item);
    }

    /**
     * 변경 실행 조치과제를 소프트 삭제합니다.
     *
     * @param changeRequestId 변경요청 ID
     * @param itemId          조치과제 ID
     * @param username        삭제자 계정명
     */
    @Transactional
    public void deleteActionItem(Long changeRequestId, Long itemId, String username) {
        findChangeRequestOrThrow(changeRequestId);
        ChangeActionItem item = findActionItemOrThrow(itemId);
        item.setIsDeleted(true);
        item.setUpdatedBy(username);

        auditLogService.logAction(username, "DELETE", "CHANGE_ACTION_ITEM: " + item.getId(),
                "조치항목 삭제: " + item.getActionTitle());
    }

    // =========================================================================
    // 4. 6대 KPI 요약 통계 집계
    // =========================================================================

    /**
     * 변경관리 6대 KPI 및 카테고리/상태/긴급도별 분포 통계를 집계합니다.
     *
     * @return 변경관리 KPI 응답 DTO
     */
    public ChangeControlKpiResponse getChangeControlKpis() {
        long total = changeRequestRepository.countByIsDeletedFalse();
        List<ChangeStatus> activeStatuses = List.of(
                ChangeStatus.SUBMITTED,
                ChangeStatus.IMPACT_ASSESSING,
                ChangeStatus.CCB_REVIEW,
                ChangeStatus.APPROVED,
                ChangeStatus.IN_PROGRESS,
                ChangeStatus.EFFECTIVENESS_CHECK
        );
        long active = changeRequestRepository.countByStatusInAndIsDeletedFalse(activeStatuses);
        long ccbPending = changeRequestRepository.countByStatusAndIsDeletedFalse(ChangeStatus.CCB_REVIEW);

        long effectiveClosed = changeRequestRepository.countEffectiveClosedChanges();
        long totalClosed = changeRequestRepository.countTotalClosedChanges();
        double passRate = totalClosed > 0 ? Math.round((effectiveClosed * 100.0 / totalClosed) * 10.0) / 10.0 : 100.0;

        // 카테고리별 집계
        Map<String, Long> categoryMap = new HashMap<>();
        for (ChangeCategory cat : ChangeCategory.values()) {
            categoryMap.put(cat.name(), 0L);
        }
        for (Object[] row : changeRequestRepository.countByCategory()) {
            if (row[0] != null) {
                categoryMap.put(((ChangeCategory) row[0]).name(), (Long) row[1]);
            }
        }

        // 상태별 집계
        Map<String, Long> statusMap = new HashMap<>();
        for (ChangeStatus st : ChangeStatus.values()) {
            statusMap.put(st.name(), 0L);
        }
        for (Object[] row : changeRequestRepository.countByStatus()) {
            if (row[0] != null) {
                statusMap.put(((ChangeStatus) row[0]).name(), (Long) row[1]);
            }
        }

        // 긴급도별 집계
        Map<String, Long> urgencyMap = new HashMap<>();
        for (ChangeUrgency ug : ChangeUrgency.values()) {
            urgencyMap.put(ug.name(), 0L);
        }
        for (Object[] row : changeRequestRepository.countByUrgency()) {
            if (row[0] != null) {
                urgencyMap.put(((ChangeUrgency) row[0]).name(), (Long) row[1]);
            }
        }

        long emergencyCount = urgencyMap.getOrDefault(ChangeUrgency.EMERGENCY.name(), 0L);

        return ChangeControlKpiResponse.builder()
                .totalChanges(total)
                .activeChanges(active)
                .ccbPendingCount(ccbPending)
                .effectivenessPassRate(passRate)
                .emergencyCount(emergencyCount)
                .closedChanges(totalClosed)
                .categoryDistribution(categoryMap)
                .statusDistribution(statusMap)
                .urgencyDistribution(urgencyMap)
                .build();
    }

    // =========================================================================
    // 헬퍼 메서드
    // =========================================================================

    private ChangeRequest findChangeRequestOrThrow(Long id) {
        return changeRequestRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new NoSuchElementException("해당 변경요청서를 찾을 수 없습니다: ID " + id));
    }

    private ChangeActionItem findActionItemOrThrow(Long id) {
        return changeActionItemRepository.findByIdAndIsDeletedFalse(id)
                .orElseThrow(() -> new NoSuchElementException("해당 조치과제를 찾을 수 없습니다: ID " + id));
    }

    private synchronized String generateNextChangeNumber() {
        String yearMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        long count = changeRequestRepository.countByIsDeletedFalse() + 1;
        String number = String.format("CR-%s-%03d", yearMonth, count);
        while (changeRequestRepository.existsByChangeNumberAndIsDeletedFalse(number)) {
            count++;
            number = String.format("CR-%s-%03d", yearMonth, count);
        }
        return number;
    }
}
