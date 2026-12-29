package com.example.ims.service;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.event.EntityChangeEvent;
import com.example.ims.repository.DesignControlItemRepository;
import com.example.ims.repository.DesignProjectRepository;
import com.example.ims.repository.DesignReviewRecordRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * <p>ISO 13485:2016 §7.3 / 21 CFR 820.30 의료기기 설계개발(Design Controls) 및 DHF 관리 서비스.</p>
 * <ul>
 *   <li>[기능 정의] 설계 프로젝트(DesignProject), 설계 통제 항목(DesignControlItem), 설계 심의 기록(DesignReviewRecord), 요구사항 추적성 매트릭스(RTM) 및 KPI 집계를 제공합니다.</li>
 *   <li>[주요 역할] 프로젝트 단계 전이 및 DHF 상태 관리, 입력-출력-검증-유효성확인 간 추적성 계산, 자동 채번 및 변경 이벤트 발행을 담당합니다.</li>
 *   <li>[트랜잭션/보안/성능 정책] 조회 메서드는 {@code @Transactional(readOnly = true)}, 등록/수정/삭제 메서드는 {@code @Transactional}을 적용하며, 소프트 삭제 및 프로젝트 소유권 검증을 수행합니다.</li>
 *   <li>[연관 컴포넌트] {@link DesignProjectRepository}, {@link DesignControlItemRepository}, {@link DesignReviewRecordRepository}, {@link ApplicationEventPublisher}</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DesignControlService {

    private final DesignProjectRepository projectRepository;
    private final DesignControlItemRepository controlItemRepository;
    private final DesignReviewRecordRepository reviewRecordRepository;
    private final ApplicationEventPublisher eventPublisher;

    // =========================================================================
    // 1. 설계 프로젝트 (Design Project) CRUD
    // =========================================================================

    /**
     * 검색 조건(키워드, 설계 단계, 프로젝트 상태, DHF 상태)에 따라 설계 프로젝트 목록을 페이징 조회합니다.
     *
     * @param keyword   검색 키워드
     * @param phase     설계 단계 필터
     * @param status    프로젝트 상태 필터
     * @param dhfStatus DHF 상태 필터
     * @param page      페이지 번호 (0-base)
     * @param size      페이지 크기
     * @return 페이징된 설계 프로젝트 응답 DTO
     */
    @Transactional(readOnly = true)
    public Page<DesignProjectResponse> getProjects(String keyword, DesignPhase phase, DesignProjectStatus status, String dhfStatus, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "startDate", "id"));
        Page<DesignProject> result = projectRepository.searchProjects(
                (keyword != null && !keyword.isBlank()) ? keyword.trim() : null,
                phase,
                status,
                (dhfStatus != null && !dhfStatus.isBlank()) ? dhfStatus.trim() : null,
                pageable
        );
        return result.map(this::toResponse);
    }

    /**
     * 프로젝트 ID로 단일 설계 프로젝트 상세 정보를 조회합니다.
     *
     * @param id 설계 프로젝트 ID
     * @return 설계 프로젝트 응답 DTO
     * @throws IllegalArgumentException 프로젝트가 존재하지 않거나 삭제된 경우
     */
    @Transactional(readOnly = true)
    public DesignProjectResponse getProjectById(Long id) {
        DesignProject project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않거나 삭제된 설계개발 프로젝트입니다. ID: " + id));
        return toResponse(project);
    }

    /**
     * 신규 설계개발 프로젝트를 생성하고 프로젝트 코드/DHF 번호 자동 채번 및 변경 이벤트를 발행합니다.
     *
     * @param request  프로젝트 생성 요청 DTO
     * @param username 생성자 계정명
     * @return 생성된 설계 프로젝트 응답 DTO
     * @throws IllegalArgumentException 프로젝트 코드 또는 DHF 번호가 중복된 경우
     */
    @Transactional
    public DesignProjectResponse createProject(DesignProjectRequest request, String username) {
        String projectCode = request.getProjectCode();
        if (projectCode == null || projectCode.isBlank()) {
            projectCode = generateProjectCode();
        } else {
            projectCode = projectCode.trim().toUpperCase();
            if (projectRepository.existsByProjectCode(projectCode)) {
                throw new IllegalArgumentException("이미 존재하는 프로젝트 코드입니다: " + projectCode);
            }
        }

        String dhfNumber = request.getDhfNumber();
        if (dhfNumber == null || dhfNumber.isBlank()) {
            dhfNumber = generateDhfNumber();
        } else {
            dhfNumber = dhfNumber.trim().toUpperCase();
            if (projectRepository.existsByDhfNumber(dhfNumber)) {
                throw new IllegalArgumentException("이미 존재하는 DHF 관리번호입니다: " + dhfNumber);
            }
        }

        DesignProject project = DesignProject.builder()
                .projectCode(projectCode)
                .projectName(request.getProjectName().trim())
                .medicalDeviceId(request.getMedicalDeviceId())
                .targetDeviceName(request.getTargetDeviceName().trim())
                .deviceClassification(request.getDeviceClassification() != null ? request.getDeviceClassification() : "CLASS_II")
                .projectLeader(request.getProjectLeader().trim())
                .department(request.getDepartment().trim())
                .startDate(request.getStartDate())
                .targetCompletionDate(request.getTargetCompletionDate())
                .actualCompletionDate(request.getActualCompletionDate())
                .currentPhase(request.getCurrentPhase() != null ? request.getCurrentPhase() : DesignPhase.PLANNING)
                .status(request.getStatus() != null ? request.getStatus() : DesignProjectStatus.ACTIVE)
                .dhfNumber(dhfNumber)
                .dhfStatus(request.getDhfStatus() != null ? request.getDhfStatus() : "OPEN")
                .riskAssessmentId(request.getRiskAssessmentId())
                .description(request.getDescription())
                .isDeleted(false)
                .createdBy(username)
                .updatedBy(username)
                .build();

        DesignProject saved = projectRepository.save(project);
        publishEvent("DESIGN_PROJECT", saved.getId(), "CREATE", username, "프로젝트 신규 등록: " + saved.getProjectCode());
        log.info("[DESIGN CONTROL] New Project Created: {} by {}", saved.getProjectCode(), username);
        return toResponse(saved);
    }

    /**
     * 기존 설계 프로젝트 정보를 수정하고 변경 이벤트를 발행합니다.
     *
     * @param id       수정할 프로젝트 ID
     * @param request  수정 요청 DTO
     * @param username 수정자 계정명
     * @return 수정된 설계 프로젝트 응답 DTO
     * @throws IllegalArgumentException 프로젝트가 존재하지 않는 경우
     */
    @Transactional
    public DesignProjectResponse updateProject(Long id, DesignProjectRequest request, String username) {
        DesignProject project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("수정할 프로젝트가 존재하지 않습니다. ID: " + id));

        project.setProjectName(request.getProjectName().trim());
        project.setMedicalDeviceId(request.getMedicalDeviceId());
        project.setTargetDeviceName(request.getTargetDeviceName().trim());
        if (request.getDeviceClassification() != null) {
            project.setDeviceClassification(request.getDeviceClassification());
        }
        project.setProjectLeader(request.getProjectLeader().trim());
        project.setDepartment(request.getDepartment().trim());
        project.setStartDate(request.getStartDate());
        project.setTargetCompletionDate(request.getTargetCompletionDate());
        project.setActualCompletionDate(request.getActualCompletionDate());
        if (request.getCurrentPhase() != null) {
            project.setCurrentPhase(request.getCurrentPhase());
        }
        if (request.getStatus() != null) {
            project.setStatus(request.getStatus());
        }
        if (request.getDhfStatus() != null) {
            project.setDhfStatus(request.getDhfStatus());
        }
        project.setRiskAssessmentId(request.getRiskAssessmentId());
        project.setDescription(request.getDescription());
        project.setUpdatedBy(username);

        DesignProject updated = projectRepository.save(project);
        publishEvent("DESIGN_PROJECT", updated.getId(), "UPDATE", username, "프로젝트 수정: " + updated.getProjectCode());
        return toResponse(updated);
    }

    /**
     * 설계 프로젝트를 소프트 삭제 처리하고 삭제 이벤트를 발행합니다.
     *
     * @param id       삭제할 프로젝트 ID
     * @param username 삭제 수행자 계정명
     * @throws IllegalArgumentException 프로젝트가 존재하지 않는 경우
     */
    @Transactional
    public void deleteProject(Long id, String username) {
        DesignProject project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("삭제할 프로젝트가 존재하지 않습니다. ID: " + id));

        project.setIsDeleted(true);
        project.setDeletedAt(LocalDateTime.now());
        project.setUpdatedBy(username);
        projectRepository.save(project);

        publishEvent("DESIGN_PROJECT", id, "DELETE", username, "프로젝트 삭제: " + project.getProjectCode());
        log.warn("[DESIGN CONTROL] Project Soft Deleted: {} by {}", project.getProjectCode(), username);
    }

    /**
     * 설계 프로젝트의 현재 단계를 다음 단계로 전이하며, 완료 단계 도달 시 상태 및 완료일을 갱신합니다.
     *
     * @param id        프로젝트 ID
     * @param nextPhase 전이할 대상 설계 단계
     * @param username  작업 수행자 계정명
     * @return 단계가 갱신된 설계 프로젝트 응답 DTO
     * @throws IllegalArgumentException 프로젝트가 존재하지 않는 경우
     */
    @Transactional
    public DesignProjectResponse advancePhase(Long id, DesignPhase nextPhase, String username) {
        DesignProject project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("프로젝트를 찾을 수 없습니다. ID: " + id));

        DesignPhase current = project.getCurrentPhase();
        project.setCurrentPhase(nextPhase);
        if (nextPhase == DesignPhase.COMPLETED) {
            project.setStatus(DesignProjectStatus.COMPLETED);
            if (project.getActualCompletionDate() == null) {
                project.setActualCompletionDate(LocalDate.now());
            }
        }
        project.setUpdatedBy(username);
        DesignProject updated = projectRepository.save(project);

        publishEvent("DESIGN_PROJECT", id, "PHASE_ADVANCE", username,
                String.format("단계 전이: %s -> %s", current.getDescription(), nextPhase.getDescription()));
        return toResponse(updated);
    }

    /**
     * 설계 프로젝트의 DHF(설계이력파일) 상태를 변경하고 이벤트를 발행합니다.
     *
     * @param id        프로젝트 ID
     * @param dhfStatus 변경할 DHF 상태값 (예: OPEN, FROZEN)
     * @param username  작업 수행자 계정명
     * @return DHF 상태가 갱신된 설계 프로젝트 응답 DTO
     * @throws IllegalArgumentException 프로젝트가 존재하지 않는 경우
     */
    @Transactional
    public DesignProjectResponse updateDhfStatus(Long id, String dhfStatus, String username) {
        DesignProject project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("프로젝트를 찾을 수 없습니다. ID: " + id));

        project.setDhfStatus(dhfStatus);
        project.setUpdatedBy(username);
        DesignProject updated = projectRepository.save(project);

        publishEvent("DESIGN_PROJECT", id, "DHF_STATUS", username, "DHF 상태 변경: " + dhfStatus);
        return toResponse(updated);
    }

    // =========================================================================
    // 2. 설계통제 항목 및 추적성 (Design Control Items)
    // =========================================================================

    /**
     * 특정 설계 프로젝트에 속한 설계 통제 항목 목록을 ID 오름차순으로 조회합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @return 설계 통제 항목 엔티티 목록
     */
    @Transactional(readOnly = true)
    public List<DesignControlItem> getControlItems(Long projectId) {
        return controlItemRepository.findByProjectIdOrderByIdAsc(projectId);
    }

    /**
     * 설계 프로젝트에 신규 통제 항목(입력/출력/검증/유효성확인/이관)을 추가합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @param request   통제 항목 생성 요청 DTO
     * @param username  등록자 계정명
     * @return 저장된 설계 통제 항목 엔티티
     * @throws IllegalArgumentException 프로젝트가 없거나 항목 코드 중복, 자기 참조 지정 시
     */
    @Transactional
    public DesignControlItem addControlItem(Long projectId, DesignControlItemRequest request, String username) {
        DesignProject project = projectRepository.findById(projectId)
                .orElseThrow(() -> new IllegalArgumentException("설계 프로젝트를 찾을 수 없습니다. ID: " + projectId));

        String itemCode = request.getItemCode();
        if (itemCode == null || itemCode.isBlank()) {
            itemCode = generateItemCode(projectId, request.getItemType());
        } else {
            itemCode = itemCode.trim().toUpperCase();
            if (controlItemRepository.existsByProjectIdAndItemCode(projectId, itemCode)) {
                throw new IllegalArgumentException("프로젝트 내 동일한 항목 코드가 이미 존재합니다: " + itemCode);
            }
        }

        if (request.getParentInputItemCode() != null && !request.getParentInputItemCode().isBlank()) {
            if (request.getParentInputItemCode().trim().equalsIgnoreCase(itemCode)) {
                throw new IllegalArgumentException("자기 자신을 상위 입력 항목(parentInputItemCode)으로 지정할 수 없습니다: " + itemCode);
            }
        }

        DesignControlItem item = DesignControlItem.builder()
                .project(project)
                .itemCode(itemCode)
                .itemType(request.getItemType())
                .title(request.getTitle().trim())
                .specification(request.getSpecification().trim())
                .acceptanceCriteria(request.getAcceptanceCriteria())
                .verificationMethod(request.getVerificationMethod())
                .verificationResult(request.getVerificationResult() != null ? request.getVerificationResult() : VerificationResultStatus.PENDING)
                .resultSummary(request.getResultSummary())
                .evidenceDocUrl(request.getEvidenceDocUrl())
                .parentInputItemCode(request.getParentInputItemCode())
                .riskHazardCode(request.getRiskHazardCode())
                .responsiblePerson(request.getResponsiblePerson().trim())
                .status(request.getStatus() != null ? request.getStatus() : "DRAFT")
                .isDeleted(false)
                .createdBy(username)
                .updatedBy(username)
                .build();

        DesignControlItem saved = controlItemRepository.save(item);
        publishEvent("DESIGN_ITEM", saved.getId(), "CREATE", username, "통제항목 등록: " + saved.getItemCode());
        return saved;
    }

    /**
     * 특정 설계 프로젝트 소속 통제 항목의 내용 및 검증 결과를 수정합니다.
     *
     * @param projectId 설계 프로젝트 ID (소속 검증용)
     * @param itemId    수정할 통제 항목 ID
     * @param request   수정 요청 DTO
     * @param username  수정자 계정명
     * @return 수정된 설계 통제 항목 엔티티
     * @throws IllegalArgumentException 항목이 없거나 프로젝트 불일치, 자기 참조 지정 시
     */
    @Transactional
    public DesignControlItem updateControlItem(Long projectId, Long itemId, DesignControlItemRequest request, String username) {
        DesignControlItem item = controlItemRepository.findById(itemId)
                .orElseThrow(() -> new IllegalArgumentException("수정할 통제 항목을 찾을 수 없습니다. ID: " + itemId));

        if (!item.getProject().getId().equals(projectId)) {
            throw new IllegalArgumentException("프로젝트 ID가 일치하지 않습니다.");
        }

        if (request.getParentInputItemCode() != null && !request.getParentInputItemCode().isBlank()) {
            if (request.getParentInputItemCode().trim().equalsIgnoreCase(item.getItemCode())) {
                throw new IllegalArgumentException("자기 자신을 상위 입력 항목(parentInputItemCode)으로 지정할 수 없습니다: " + item.getItemCode());
            }
        }

        item.setItemType(request.getItemType());
        item.setTitle(request.getTitle().trim());
        item.setSpecification(request.getSpecification().trim());
        item.setAcceptanceCriteria(request.getAcceptanceCriteria());
        item.setVerificationMethod(request.getVerificationMethod());
        if (request.getVerificationResult() != null) {
            item.setVerificationResult(request.getVerificationResult());
        }
        item.setResultSummary(request.getResultSummary());
        item.setEvidenceDocUrl(request.getEvidenceDocUrl());
        item.setParentInputItemCode(request.getParentInputItemCode());
        item.setRiskHazardCode(request.getRiskHazardCode());
        item.setResponsiblePerson(request.getResponsiblePerson().trim());
        if (request.getStatus() != null) {
            item.setStatus(request.getStatus());
        }
        item.setUpdatedBy(username);

        DesignControlItem updated = controlItemRepository.save(item);
        publishEvent("DESIGN_ITEM", updated.getId(), "UPDATE", username, "통제항목 수정: " + updated.getItemCode());
        return updated;
    }

    /**
     * 설계 통제 항목을 소프트 삭제 처리합니다.
     *
     * @param projectId 설계 프로젝트 ID (소속 검증용)
     * @param itemId    삭제할 통제 항목 ID
     * @param username  삭제자 계정명
     * @throws IllegalArgumentException 항목이 없거나 프로젝트 ID가 일치하지 않는 경우
     */
    @Transactional
    public void deleteControlItem(Long projectId, Long itemId, String username) {
        DesignControlItem item = controlItemRepository.findById(itemId)
                .orElseThrow(() -> new IllegalArgumentException("삭제할 통제 항목을 찾을 수 없습니다. ID: " + itemId));

        if (!item.getProject().getId().equals(projectId)) {
            throw new IllegalArgumentException("프로젝트 ID가 일치하지 않습니다.");
        }

        item.setIsDeleted(true);
        item.setDeletedAt(LocalDateTime.now());
        item.setUpdatedBy(username);
        controlItemRepository.save(item);

        publishEvent("DESIGN_ITEM", itemId, "DELETE", username, "통제항목 삭제: " + item.getItemCode());
    }

    // =========================================================================
    // 3. 설계 심의 및 단계 게이트 (Design Reviews)
    // =========================================================================

    /**
     * 특정 설계 프로젝트의 설계 심의(Design Review) 기록 목록을 심의일 내림차순으로 조회합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @return 설계 심의 기록 엔티티 목록
     */
    @Transactional(readOnly = true)
    public List<DesignReviewRecord> getReviewRecords(Long projectId) {
        return reviewRecordRepository.findByProjectIdOrderByReviewDateDesc(projectId);
    }

    /**
     * 설계 프로젝트에 신규 설계 심의 및 단계 게이트 판정 기록을 등록합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @param request   설계 심의 생성 요청 DTO
     * @param username  등록자 계정명
     * @return 저장된 설계 심의 기록 엔티티
     * @throws IllegalArgumentException 프로젝트가 없거나 심의 번호가 중복된 경우
     */
    @Transactional
    public DesignReviewRecord addReviewRecord(Long projectId, DesignReviewRecordRequest request, String username) {
        DesignProject project = projectRepository.findById(projectId)
                .orElseThrow(() -> new IllegalArgumentException("설계 프로젝트를 찾을 수 없습니다. ID: " + projectId));

        String reviewNumber = request.getReviewNumber();
        if (reviewNumber == null || reviewNumber.isBlank()) {
            reviewNumber = generateReviewNumber(projectId);
        } else {
            reviewNumber = reviewNumber.trim().toUpperCase();
            if (reviewRecordRepository.existsByProjectIdAndReviewNumber(projectId, reviewNumber)) {
                throw new IllegalArgumentException("프로젝트 내 동일한 심의 번호가 이미 존재합니다: " + reviewNumber);
            }
        }

        DesignReviewRecord record = DesignReviewRecord.builder()
                .project(project)
                .reviewNumber(reviewNumber)
                .reviewPhase(request.getReviewPhase())
                .reviewTitle(request.getReviewTitle().trim())
                .reviewDate(request.getReviewDate())
                .attendees(request.getAttendees().trim())
                .reviewSummary(request.getReviewSummary().trim())
                .actionItems(request.getActionItems())
                .gateDecision(request.getGateDecision() != null ? request.getGateDecision() : GateDecision.GO)
                .approvalDocumentId(request.getApprovalDocumentId())
                .isDeleted(false)
                .createdBy(username)
                .updatedBy(username)
                .build();

        DesignReviewRecord saved = reviewRecordRepository.save(record);
        publishEvent("DESIGN_REVIEW", saved.getId(), "CREATE", username, "설계심의 등록: " + saved.getReviewNumber());
        return saved;
    }

    /**
     * 설계 심의 기록을 수정합니다.
     *
     * @param projectId 설계 프로젝트 ID (소속 검증용)
     * @param recordId  수정할 심의 기록 ID
     * @param request   수정 요청 DTO
     * @param username  수정자 계정명
     * @return 수정된 설계 심의 기록 엔티티
     * @throws IllegalArgumentException 심의 기록이 없거나 프로젝트 ID가 일치하지 않는 경우
     */
    @Transactional
    public DesignReviewRecord updateReviewRecord(Long projectId, Long recordId, DesignReviewRecordRequest request, String username) {
        DesignReviewRecord record = reviewRecordRepository.findById(recordId)
                .orElseThrow(() -> new IllegalArgumentException("수정할 심의 기록을 찾을 수 없습니다. ID: " + recordId));

        if (!record.getProject().getId().equals(projectId)) {
            throw new IllegalArgumentException("프로젝트 ID가 일치하지 않습니다.");
        }

        record.setReviewPhase(request.getReviewPhase());
        record.setReviewTitle(request.getReviewTitle().trim());
        record.setReviewDate(request.getReviewDate());
        record.setAttendees(request.getAttendees().trim());
        record.setReviewSummary(request.getReviewSummary().trim());
        record.setActionItems(request.getActionItems());
        if (request.getGateDecision() != null) {
            record.setGateDecision(request.getGateDecision());
        }
        record.setApprovalDocumentId(request.getApprovalDocumentId());
        record.setUpdatedBy(username);

        DesignReviewRecord updated = reviewRecordRepository.save(record);
        publishEvent("DESIGN_REVIEW", updated.getId(), "UPDATE", username, "설계심의 수정: " + updated.getReviewNumber());
        return updated;
    }

    /**
     * 설계 심의 기록을 소프트 삭제 처리합니다.
     *
     * @param projectId 설계 프로젝트 ID (소속 검증용)
     * @param recordId  삭제할 심의 기록 ID
     * @param username  삭제자 계정명
     * @throws IllegalArgumentException 심의 기록이 없거나 프로젝트 ID가 일치하지 않는 경우
     */
    @Transactional
    public void deleteReviewRecord(Long projectId, Long recordId, String username) {
        DesignReviewRecord record = reviewRecordRepository.findById(recordId)
                .orElseThrow(() -> new IllegalArgumentException("삭제할 심의 기록을 찾을 수 없습니다. ID: " + recordId));

        if (!record.getProject().getId().equals(projectId)) {
            throw new IllegalArgumentException("프로젝트 ID가 일치하지 않습니다.");
        }

        record.setIsDeleted(true);
        record.setDeletedAt(LocalDateTime.now());
        record.setUpdatedBy(username);
        reviewRecordRepository.save(record);

        publishEvent("DESIGN_REVIEW", recordId, "DELETE", username, "설계심의 삭제: " + record.getReviewNumber());
    }

    // =========================================================================
    // 4. 요구사항 추적성 매트릭스 (RTM) 계산
    // =========================================================================

    /**
     * 설계 입력(DI) 기준으로 출력(DO), 검증(DV), 유효성확인(VAL) 항목을 매핑하여 요구사항 추적성 매트릭스(RTM)를 산출합니다.
     *
     * @param projectId 설계 프로젝트 ID
     * @return 요구사항 추적성 매트릭스 DTO 목록
     */
    @Transactional(readOnly = true)
    public List<DesignTraceabilityMatrixDto> getTraceabilityMatrix(Long projectId) {
        List<DesignControlItem> allItems = controlItemRepository.findByProjectIdOrderByIdAsc(projectId);

        List<DesignControlItem> inputs = allItems.stream()
                .filter(i -> i.getItemType() == DesignItemType.DESIGN_INPUT)
                .collect(Collectors.toList());

        Map<String, List<DesignControlItem>> outputsByParent = allItems.stream()
                .filter(i -> i.getItemType() == DesignItemType.DESIGN_OUTPUT && i.getParentInputItemCode() != null)
                .collect(Collectors.groupingBy(DesignControlItem::getParentInputItemCode));

        Map<String, List<DesignControlItem>> verificationsByParent = allItems.stream()
                .filter(i -> i.getItemType() == DesignItemType.DESIGN_VERIFICATION && i.getParentInputItemCode() != null)
                .collect(Collectors.groupingBy(DesignControlItem::getParentInputItemCode));

        Map<String, List<DesignControlItem>> validationsByParent = allItems.stream()
                .filter(i -> i.getItemType() == DesignItemType.DESIGN_VALIDATION && i.getParentInputItemCode() != null)
                .collect(Collectors.groupingBy(DesignControlItem::getParentInputItemCode));

        List<DesignTraceabilityMatrixDto> matrix = new ArrayList<>();

        for (DesignControlItem di : inputs) {
            String inputCode = di.getItemCode();
            List<DesignControlItem> matchingOutputs = outputsByParent.getOrDefault(inputCode, Collections.emptyList());
            List<DesignControlItem> matchingVers = verificationsByParent.getOrDefault(inputCode, Collections.emptyList());
            List<DesignControlItem> matchingVals = validationsByParent.getOrDefault(inputCode, Collections.emptyList());

            String outputCode = matchingOutputs.stream().map(DesignControlItem::getItemCode).collect(Collectors.joining(", "));
            String outputTitle = matchingOutputs.stream().map(DesignControlItem::getTitle).collect(Collectors.joining(", "));

            String verCode = matchingVers.stream().map(DesignControlItem::getItemCode).collect(Collectors.joining(", "));
            String verMethod = matchingVers.stream().map(v -> Optional.ofNullable(v.getVerificationMethod()).orElse("")).collect(Collectors.joining(", "));
            String verResult = matchingVers.stream().map(v -> v.getVerificationResult() != null ? v.getVerificationResult().name() : "PENDING").collect(Collectors.joining(", "));

            String valCode = matchingVals.stream().map(DesignControlItem::getItemCode).collect(Collectors.joining(", "));
            String valResult = matchingVals.stream().map(v -> v.getVerificationResult() != null ? v.getVerificationResult().name() : "PENDING").collect(Collectors.joining(", "));

            boolean hasOutput = !matchingOutputs.isEmpty();
            boolean hasVerOrVal = !matchingVers.isEmpty() || !matchingVals.isEmpty();
            boolean verPass = matchingVers.stream().allMatch(v -> v.getVerificationResult() == VerificationResultStatus.PASS);
            boolean valPass = matchingVals.stream().allMatch(v -> v.getVerificationResult() == VerificationResultStatus.PASS);
            boolean fullyTraced = hasOutput && hasVerOrVal && verPass && valPass;

            matrix.add(DesignTraceabilityMatrixDto.builder()
                    .inputItemCode(inputCode)
                    .inputTitle(di.getTitle())
                    .inputSpecification(di.getSpecification())
                    .outputItemCode(!outputCode.isBlank() ? outputCode : "-")
                    .outputTitle(!outputTitle.isBlank() ? outputTitle : "-")
                    .verificationItemCode(!verCode.isBlank() ? verCode : "-")
                    .verificationMethod(!verMethod.isBlank() ? verMethod : "-")
                    .verificationResult(!verResult.isBlank() ? verResult : "PENDING")
                    .validationItemCode(!valCode.isBlank() ? valCode : "-")
                    .validationResult(!valResult.isBlank() ? valResult : "PENDING")
                    .riskHazardCode(di.getRiskHazardCode() != null ? di.getRiskHazardCode() : "-")
                    .fullyTraced(fullyTraced)
                    .build());
        }

        return matrix;
    }

    // =========================================================================
    // 5. 종합 KPI 지표 집계
    // =========================================================================

    /**
     * 전 프로젝트의 설계 입력 중 완전 추적된 입력의 비율(%). 설계 입력이 없으면 null(자료 없음).
     * 완전 추적의 기준은 추적성 매트릭스(RTM)와 같다.
     */
    private Double overallTraceabilityRate() {
        List<DesignTraceabilityMatrixDto> rows = projectRepository.findAll().stream()
                .flatMap(p -> getTraceabilityMatrix(p.getId()).stream())
                .toList();
        if (rows.isEmpty()) return null;
        long traced = rows.stream().filter(DesignTraceabilityMatrixDto::isFullyTraced).count();
        return Math.round(traced * 1000.0 / rows.size()) / 10.0;
    }

    /**
     * 전체 설계개발 프로젝트의 검증 합격률, 단계/상태 분포, DHF 현황 등 종합 KPI 지표를 집계합니다.
     *
     * @return 설계개발 KPI 응답 DTO
     */
    @Transactional(readOnly = true)
    public DesignKpiResponse getDesignKpis() {
        long totalProjects = projectRepository.count();
        long activeProjects = projectRepository.countByStatus(DesignProjectStatus.ACTIVE);
        long openDhf = projectRepository.countByDhfStatus("OPEN");
        long frozenDhf = projectRepository.countByDhfStatus("FROZEN");
        long pendingReviews = reviewRecordRepository.countByGateDecision(GateDecision.HOLD)
                + reviewRecordRepository.countByGateDecision(GateDecision.CONDITIONAL_GO);
        long totalItems = controlItemRepository.count();

        // Pass rate calculation
        List<Object[]> verResults = controlItemRepository.countGlobalVerificationResultGroup();
        long passCount = 0;
        long testedCount = 0;
        Map<String, Long> verResultMap = new HashMap<>();
        for (Object[] row : verResults) {
            VerificationResultStatus res = (VerificationResultStatus) row[0];
            Long count = (Long) row[1];
            if (res != null) {
                verResultMap.put(res.name(), count);
                if (res == VerificationResultStatus.PASS) passCount += count;
                if (res == VerificationResultStatus.PASS || res == VerificationResultStatus.FAIL) testedCount += count;
            }
        }
        double passRate = testedCount > 0 ? (double) passCount / testedCount * 100.0 : 0.0;

        // Phase distribution
        Map<String, Long> phaseMap = new LinkedHashMap<>();
        for (DesignPhase p : DesignPhase.values()) {
            phaseMap.put(p.name(), 0L);
        }
        for (Object[] row : projectRepository.countByPhaseGroup()) {
            DesignPhase p = (DesignPhase) row[0];
            Long count = (Long) row[1];
            if (p != null) phaseMap.put(p.name(), count);
        }

        // Status distribution
        Map<String, Long> statusMap = new LinkedHashMap<>();
        for (DesignProjectStatus s : DesignProjectStatus.values()) {
            statusMap.put(s.name(), 0L);
        }
        for (Object[] row : projectRepository.countByStatusGroup()) {
            DesignProjectStatus s = (DesignProjectStatus) row[0];
            Long count = (Long) row[1];
            if (s != null) statusMap.put(s.name(), count);
        }

        return DesignKpiResponse.builder()
                .totalProjects(totalProjects)
                .activeProjects(activeProjects)
                .overallVerificationPassRate(Math.round(passRate * 10.0) / 10.0)
                .overallTraceabilityRate(overallTraceabilityRate())
                .openDhfCount(openDhf)
                .frozenDhfCount(frozenDhf)
                .pendingReviewCount(pendingReviews)
                .totalControlItems(totalItems)
                .phaseDistribution(phaseMap)
                .statusDistribution(statusMap)
                .verificationResultDistribution(verResultMap)
                .build();
    }

    // =========================================================================
    // 6. DTO 변환 및 채번 헬퍼
    // =========================================================================

    /**
     * DesignProject 엔티티와 하위 통제 항목 통계를 결합해 응답 DTO로 변환합니다.
     *
     * @param p 설계 프로젝트 엔티티
     * @return 변환된 설계 프로젝트 응답 DTO
     */
    private DesignProjectResponse toResponse(DesignProject p) {
        List<DesignControlItem> items = controlItemRepository.findByProjectIdOrderByIdAsc(p.getId());
        long totalItems = items.size();
        long inputs = items.stream().filter(i -> i.getItemType() == DesignItemType.DESIGN_INPUT).count();
        long outputs = items.stream().filter(i -> i.getItemType() == DesignItemType.DESIGN_OUTPUT).count();
        long verifs = items.stream().filter(i -> i.getItemType() == DesignItemType.DESIGN_VERIFICATION).count();
        long valids = items.stream().filter(i -> i.getItemType() == DesignItemType.DESIGN_VALIDATION).count();
        long transfers = items.stream().filter(i -> i.getItemType() == DesignItemType.DESIGN_TRANSFER).count();

        long pass = items.stream().filter(i -> i.getVerificationResult() == VerificationResultStatus.PASS).count();
        long fail = items.stream().filter(i -> i.getVerificationResult() == VerificationResultStatus.FAIL).count();
        long pending = items.stream().filter(i -> i.getVerificationResult() == VerificationResultStatus.PENDING).count();

        long reviews = reviewRecordRepository.countByProjectId(p.getId());

        long tested = pass + fail;
        double passRate = tested > 0 ? (double) pass / tested * 100.0 : 0.0;
        double traceRate = inputs > 0 ? Math.min(100.0, (double) (outputs + verifs) / (inputs * 2) * 100.0) : 0.0;

        return DesignProjectResponse.builder()
                .id(p.getId())
                .version(p.getVersion())
                .projectCode(p.getProjectCode())
                .projectName(p.getProjectName())
                .medicalDeviceId(p.getMedicalDeviceId())
                .targetDeviceName(p.getTargetDeviceName())
                .deviceClassification(p.getDeviceClassification())
                .projectLeader(p.getProjectLeader())
                .department(p.getDepartment())
                .startDate(p.getStartDate())
                .targetCompletionDate(p.getTargetCompletionDate())
                .actualCompletionDate(p.getActualCompletionDate())
                .currentPhase(p.getCurrentPhase())
                .currentPhaseLabel(p.getCurrentPhase() != null ? p.getCurrentPhase().getDescription() : "-")
                .status(p.getStatus())
                .statusLabel(p.getStatus() != null ? p.getStatus().getDescription() : "-")
                .dhfNumber(p.getDhfNumber())
                .dhfStatus(p.getDhfStatus())
                .riskAssessmentId(p.getRiskAssessmentId())
                .description(p.getDescription())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .createdBy(p.getCreatedBy())
                .updatedBy(p.getUpdatedBy())
                .totalControlItemCount(totalItems)
                .inputCount(inputs)
                .outputCount(outputs)
                .verificationCount(verifs)
                .validationCount(valids)
                .transferCount(transfers)
                .passCount(pass)
                .failCount(fail)
                .pendingCount(pending)
                .reviewCount(reviews)
                .verificationPassRate(Math.round(passRate * 10.0) / 10.0)
                .traceabilityRate(Math.round(traceRate * 10.0) / 10.0)
                .build();
    }

    private String generateProjectCode() {
        int year = LocalDate.now().getYear();
        long next = com.example.ims.util.DocumentNumbers.nextSequence(projectRepository.findUsedProjectCodes("DP-"), "DP-\\d{4}-(\\d{1,12})");
        return String.format("DP-%d-%03d", year, next);
    }

    private String generateDhfNumber() {
        int year = LocalDate.now().getYear();
        long next = com.example.ims.util.DocumentNumbers.nextSequence(projectRepository.findUsedDhfNumbers("DHF-"), "DHF-\\d{4}-(\\d{1,12})");
        return String.format("DHF-%d-%03d", year, next);
    }

    private String generateItemCode(Long projectId, DesignItemType type) {
        String prefix = switch (type) {
            case DESIGN_INPUT -> "DI";
            case DESIGN_OUTPUT -> "DO";
            case DESIGN_VERIFICATION -> "DV";
            case DESIGN_VALIDATION -> "VAL";
            case DESIGN_TRANSFER -> "TRF";
        };
        long next = com.example.ims.util.DocumentNumbers.nextSequence(controlItemRepository.findUsedNumbers(projectId), "[A-Z]+-(\\d{1,12})");
        return String.format("%s-%03d", prefix, next);
    }

    private String generateReviewNumber(Long projectId) {
        long next = com.example.ims.util.DocumentNumbers.nextSequence(reviewRecordRepository.findUsedNumbers(projectId), "DR-(\\d{1,12})");
        return String.format("DR-%03d", next);
    }

    private void publishEvent(String entityType, Long entityId, String action, String username, String description) {
        try {
            eventPublisher.publishEvent(EntityChangeEvent.builder()
                    .entityType(entityType)
                    .entityId(entityId)
                    .action(action)
                    .modifier(username)
                    .modifierUsername(username)
                    .description(description)
                    .build());
        } catch (Exception e) {
            log.warn("[DESIGN CONTROL] Event publishing failed: {}", e.getMessage());
        }
    }
}
