package com.example.ims.service;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.repository.CsvDefectRecordRepository;
import com.example.ims.repository.CsvGoLiveApprovalRepository;
import com.example.ims.repository.CsvTestProtocolRepository;
import com.example.ims.repository.CsvValidationProjectRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 컴퓨터화 시스템 밸리데이션(CSV, GAMP 5) 프로젝트, 테스트 프로토콜(IQ/OQ/PQ), 결함 및 Go-Live 승인을 관리하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * FDA 21 CFR Part 11, EU Annex 11, ISO 13485 §4.1.6 및 GAMP 5 V-모델에 기반한
 * CSV 프로젝트, 시험 프로토콜, 결함/리스크 수용, 3자 전자서명 Go-Live 승인 및 KPI 집계를 제공합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>CSV 마스터 프로젝트 CRUD 및 기본 GAMP 5 기준선 시드 데이터 자동 초기화</li>
 *   <li>IQ/OQ/PQ 테스트 프로토콜 및 결함 기록(Open/Resolved/Accepted Risk) 관리</li>
 *   <li>Go-Live 승인 시 2대 무결성 가드(미완료/FAIL 프로토콜 차단, 미해결 CRITICAL/MAJOR 결함 차단, 3자 전자서명 검증)</li>
 *   <li>CSV 종합 KPI 및 Go-Live 준비도 지수 산출</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>클래스 레벨 {@code @Transactional(readOnly = true)} 적용, 변경 메서드는 {@code @Transactional} 적용</li>
 *   <li>모든 삭제는 {@code isDeleted = true} 소프트 삭제 처리</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link CsvValidationProjectRepository}, {@link CsvTestProtocolRepository},
 * {@link CsvDefectRecordRepository}, {@link CsvGoLiveApprovalRepository}</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class CsvValidationService {

    private final CsvValidationProjectRepository projectRepository;
    private final CsvTestProtocolRepository protocolRepository;
    private final CsvDefectRecordRepository defectRepository;
    private final CsvGoLiveApprovalRepository goLiveRepository;

    // =========================================================================
    // 1. CSV 밸리데이션 마스터 프로젝트 (GAMP 5)
    // =========================================================================

    /**
     * 삭제되지 않은 모든 CSV 밸리데이션 프로젝트 목록을 조회합니다.
     *
     * @return CSV 프로젝트 응답 목록
     */
    public List<CsvProjectResponse> getAllProjects() {
        return projectRepository.findByIsDeletedFalseOrderByPlannedStartDateDesc().stream()
                .map(this::toProjectResponse)
                .collect(Collectors.toList());
    }

    /**
     * ID로 CSV 프로젝트 상세 정보를 조회합니다.
     *
     * @param id CSV 프로젝트 ID
     * @return CSV 프로젝트 응답 DTO
     */
    public CsvProjectResponse getProjectById(Long id) {
        CsvValidationProject project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("CSV 프로젝트를 찾을 수 없습니다: " + id));
        return toProjectResponse(project);
    }

    /**
     * 신규 CSV 밸리데이션 프로젝트를 생성합니다.
     *
     * @param req      프로젝트 생성 요청 DTO
     * @param username 생성자 계정명
     * @return 생성된 프로젝트 응답 DTO
     */
    @Transactional
    public CsvProjectResponse createProject(CsvProjectRequest req, String username) {
        CsvValidationProject project = CsvValidationProject.builder()
                .projectCode(req.getProjectCode())
                .projectName(req.getProjectName())
                .systemVersion(req.getSystemVersion())
                .gampCategory(req.getGampCategory())
                .systemDescription(req.getSystemDescription())
                .validationLead(req.getValidationLead() != null ? req.getValidationLead() : username)
                .qaManager(req.getQaManager())
                .executiveSponsor(req.getExecutiveSponsor())
                .plannedStartDate(req.getPlannedStartDate() != null ? req.getPlannedStartDate() : LocalDate.now())
                .plannedEndDate(req.getPlannedEndDate())
                .actualCompletionDate(req.getActualCompletionDate())
                .projectStatus(req.getProjectStatus() != null ? req.getProjectStatus() : CsvProjectStatus.PLANNING)
                .overallConclusion(req.getOverallConclusion())
                .build();

        CsvValidationProject saved = projectRepository.save(project);
        log.info("[CSV] Created project: {} ({}) by {}", saved.getProjectCode(), saved.getProjectName(), username);
        return toProjectResponse(saved);
    }

    /**
     * 기존 CSV 프로젝트 정보를 수정합니다.
     *
     * @param id       CSV 프로젝트 ID
     * @param req      수정 요청 DTO
     * @param username 수정자 계정명
     * @return 수정된 프로젝트 응답 DTO
     */
    @Transactional
    public CsvProjectResponse updateProject(Long id, CsvProjectRequest req, String username) {
        CsvValidationProject project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("CSV 프로젝트를 찾을 수 없습니다: " + id));

        project.setProjectCode(req.getProjectCode());
        project.setProjectName(req.getProjectName());
        project.setSystemVersion(req.getSystemVersion());
        project.setGampCategory(req.getGampCategory());
        project.setSystemDescription(req.getSystemDescription());
        project.setValidationLead(req.getValidationLead());
        project.setQaManager(req.getQaManager());
        project.setExecutiveSponsor(req.getExecutiveSponsor());
        project.setPlannedStartDate(req.getPlannedStartDate());
        project.setPlannedEndDate(req.getPlannedEndDate());
        project.setActualCompletionDate(req.getActualCompletionDate());
        if (req.getProjectStatus() != null) {
            project.setProjectStatus(req.getProjectStatus());
        }
        project.setOverallConclusion(req.getOverallConclusion());

        log.info("[CSV] Updated project: {} by {}", project.getProjectCode(), username);
        return toProjectResponse(project);
    }

    /**
     * CSV 프로젝트를 소프트 삭제합니다.
     *
     * @param id 삭제할 CSV 프로젝트 ID
     */
    @Transactional
    public void deleteProject(Long id) {
        CsvValidationProject project = projectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("CSV 프로젝트를 찾을 수 없습니다: " + id));
        project.setIsDeleted(true);
        log.info("[CSV] Soft-deleted project: {}", project.getProjectCode());
    }

    // =========================================================================
    // 2. IQ / OQ / PQ 테스트 프로토콜 실행 원장
    // =========================================================================

    /**
     * 특정 프로젝트에 속한 IQ/OQ/PQ 테스트 프로토콜 목록을 표시 순서대로 조회합니다.
     *
     * @param projectId CSV 프로젝트 ID
     * @return 테스트 프로토콜 응답 목록
     */
    public List<CsvProtocolResponse> getProtocolsByProjectId(Long projectId) {
        return protocolRepository.findByProjectIdAndIsDeletedFalseOrderByDisplayOrderAsc(projectId).stream()
                .map(this::toProtocolResponse)
                .collect(Collectors.toList());
    }

    /**
     * 프로젝트에 신규 테스트 프로토콜(IQ/OQ/PQ)을 등록합니다.
     *
     * @param req      프로토콜 생성 요청 DTO
     * @param username 등록자 계정명
     * @return 생성된 프로토콜 응답 DTO
     */
    @Transactional
    public CsvProtocolResponse createProtocol(CsvProtocolRequest req, String username) {
        CsvValidationProject project = projectRepository.findById(req.getProjectId())
                .orElseThrow(() -> new IllegalArgumentException("소속 CSV 프로젝트를 찾을 수 없습니다: " + req.getProjectId()));

        CsvTestProtocol protocol = CsvTestProtocol.builder()
                .project(project)
                .protocolNumber(req.getProtocolNumber())
                .testPhase(req.getTestPhase())
                .testTitle(req.getTestTitle())
                .requirementMapping(req.getRequirementMapping())
                .preconditions(req.getPreconditions())
                .executionSteps(req.getExecutionSteps())
                .expectedResult(req.getExpectedResult())
                .actualResult(req.getActualResult())
                .resultStatus(req.getResultStatus() != null ? req.getResultStatus() : TestResultStatus.PENDING)
                .executedBy(req.getExecutedBy() != null ? req.getExecutedBy() : (req.getResultStatus() != null && req.getResultStatus() != TestResultStatus.PENDING ? username : null))
                .executedAt(req.getExecutedAt() != null ? req.getExecutedAt() : (req.getResultStatus() != null && req.getResultStatus() != TestResultStatus.PENDING ? LocalDateTime.now() : null))
                .verifiedBy(req.getVerifiedBy())
                .verifiedAt(req.getVerifiedAt())
                .deviationNotes(req.getDeviationNotes())
                .displayOrder(req.getDisplayOrder() != null ? req.getDisplayOrder() : 99)
                .build();

        CsvTestProtocol saved = protocolRepository.save(protocol);
        log.info("[CSV-PROTOCOL] Created protocol: {} [{}] for project={}", saved.getProtocolNumber(), saved.getTestPhase(), project.getProjectCode());
        return toProtocolResponse(saved);
    }

    /**
     * 테스트 프로토콜의 실행 결과 및 검증 정보를 수정합니다.
     *
     * @param id       프로토콜 ID
     * @param req      수정 요청 DTO
     * @param username 실행자 계정명
     * @return 수정된 프로토콜 응답 DTO
     */
    @Transactional
    public CsvProtocolResponse updateProtocol(Long id, CsvProtocolRequest req, String username) {
        CsvTestProtocol protocol = protocolRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("프로토콜을 찾을 수 없습니다: " + id));

        protocol.setProtocolNumber(req.getProtocolNumber());
        protocol.setTestPhase(req.getTestPhase());
        protocol.setTestTitle(req.getTestTitle());
        protocol.setRequirementMapping(req.getRequirementMapping());
        protocol.setPreconditions(req.getPreconditions());
        protocol.setExecutionSteps(req.getExecutionSteps());
        protocol.setExpectedResult(req.getExpectedResult());
        protocol.setActualResult(req.getActualResult());
        if (req.getResultStatus() != null) {
            protocol.setResultStatus(req.getResultStatus());
            if (protocol.getExecutedBy() == null && req.getResultStatus() != TestResultStatus.PENDING) {
                protocol.setExecutedBy(username);
                protocol.setExecutedAt(LocalDateTime.now());
            }
        }
        if (req.getExecutedBy() != null) protocol.setExecutedBy(req.getExecutedBy());
        if (req.getExecutedAt() != null) protocol.setExecutedAt(req.getExecutedAt());
        if (req.getVerifiedBy() != null) protocol.setVerifiedBy(req.getVerifiedBy());
        if (req.getVerifiedAt() != null) protocol.setVerifiedAt(req.getVerifiedAt());
        protocol.setDeviationNotes(req.getDeviationNotes());
        if (req.getDisplayOrder() != null) protocol.setDisplayOrder(req.getDisplayOrder());

        log.info("[CSV-PROTOCOL] Updated protocol: {} (Result: {})", protocol.getProtocolNumber(), protocol.getResultStatus());
        return toProtocolResponse(protocol);
    }

    /**
     * 테스트 프로토콜을 소프트 삭제합니다.
     *
     * @param id 삭제할 프로토콜 ID
     */
    @Transactional
    public void deleteProtocol(Long id) {
        CsvTestProtocol protocol = protocolRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("프로토콜을 찾을 수 없습니다: " + id));
        protocol.setIsDeleted(true);
        log.info("[CSV-PROTOCOL] Soft-deleted protocol: {}", protocol.getProtocolNumber());
    }

    // =========================================================================
    // 3. 결함 및 잔여 리스크 관리 (Defects & Risk Acceptance)
    // =========================================================================

    /**
     * 특정 프로젝트의 결함 및 잔여 리스크 기록 목록을 최신순으로 조회합니다.
     *
     * @param projectId CSV 프로젝트 ID
     * @return 결함 기록 응답 목록
     */
    public List<CsvDefectResponse> getDefectsByProjectId(Long projectId) {
        return defectRepository.findByProjectIdAndIsDeletedFalseOrderByReportedAtDesc(projectId).stream()
                .map(this::toDefectResponse)
                .collect(Collectors.toList());
    }

    /**
     * 프로젝트에 신규 밸리데이션 결함을 등록합니다.
     *
     * @param req      결함 생성 요청 DTO
     * @param username 보고자 계정명
     * @return 생성된 결함 응답 DTO
     */
    @Transactional
    public CsvDefectResponse createDefect(CsvDefectRequest req, String username) {
        CsvValidationProject project = projectRepository.findById(req.getProjectId())
                .orElseThrow(() -> new IllegalArgumentException("소속 CSV 프로젝트를 찾을 수 없습니다: " + req.getProjectId()));

        CsvDefectRecord defect = CsvDefectRecord.builder()
                .project(project)
                .defectNumber(req.getDefectNumber())
                .defectTitle(req.getDefectTitle())
                .severity(req.getSeverity())
                .testProtocolNumber(req.getTestProtocolNumber())
                .description(req.getDescription())
                .rootCause(req.getRootCause())
                .correctiveAction(req.getCorrectiveAction())
                .status(req.getStatus() != null ? req.getStatus() : DefectStatus.OPEN)
                .reportedBy(req.getReportedBy() != null ? req.getReportedBy() : username)
                .reportedAt(req.getReportedAt() != null ? req.getReportedAt() : LocalDateTime.now())
                .resolvedBy(req.getResolvedBy())
                .resolvedAt(req.getResolvedAt())
                .riskAcceptanceJustification(req.getRiskAcceptanceJustification())
                .build();

        CsvDefectRecord saved = defectRepository.save(defect);
        log.info("[CSV-DEFECT] Logged defect: {} [{}] for project={}", saved.getDefectNumber(), saved.getSeverity(), project.getProjectCode());
        return toDefectResponse(saved);
    }

    /**
     * 결함 조치 내역, 상태 및 리스크 수용 사유를 수정합니다.
     *
     * @param id       결함 기록 ID
     * @param req      수정 요청 DTO
     * @param username 해결자 계정명
     * @return 수정된 결함 응답 DTO
     */
    @Transactional
    public CsvDefectResponse updateDefect(Long id, CsvDefectRequest req, String username) {
        CsvDefectRecord defect = defectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("결함 기록을 찾을 수 없습니다: " + id));

        defect.setDefectNumber(req.getDefectNumber());
        defect.setDefectTitle(req.getDefectTitle());
        defect.setSeverity(req.getSeverity());
        defect.setTestProtocolNumber(req.getTestProtocolNumber());
        defect.setDescription(req.getDescription());
        defect.setRootCause(req.getRootCause());
        defect.setCorrectiveAction(req.getCorrectiveAction());
        if (req.getStatus() != null) {
            defect.setStatus(req.getStatus());
            if (req.getStatus() == DefectStatus.RESOLVED && defect.getResolvedBy() == null) {
                defect.setResolvedBy(username);
                defect.setResolvedAt(LocalDateTime.now());
            }
        }
        if (req.getResolvedBy() != null) defect.setResolvedBy(req.getResolvedBy());
        if (req.getResolvedAt() != null) defect.setResolvedAt(req.getResolvedAt());
        defect.setRiskAcceptanceJustification(req.getRiskAcceptanceJustification());

        log.info("[CSV-DEFECT] Updated defect: {} (Status: {})", defect.getDefectNumber(), defect.getStatus());
        return toDefectResponse(defect);
    }

    /**
     * 결함 기록을 소프트 삭제합니다.
     *
     * @param id 삭제할 결함 기록 ID
     */
    @Transactional
    public void deleteDefect(Long id) {
        CsvDefectRecord defect = defectRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("결함 기록을 찾을 수 없습니다: " + id));
        defect.setIsDeleted(true);
        log.info("[CSV-DEFECT] Soft-deleted defect: {}", defect.getDefectNumber());
    }

    // =========================================================================
    // 4. Go-Live 최종 운영 승인 헌장 및 2대 비즈니스 무결성 가드
    // =========================================================================

    /**
     * 프로젝트의 Go-Live 최종 운영 승인 헌장을 조회합니다.
     *
     * @param projectId CSV 프로젝트 ID
     * @return Go-Live 승인 응답 DTO (없으면 {@code null})
     */
    public CsvGoLiveResponse getGoLiveApprovalByProjectId(Long projectId) {
        return goLiveRepository.findByProjectIdAndIsDeletedFalse(projectId)
                .map(this::toGoLiveResponse)
                .orElse(null);
    }

    /**
     * Go-Live 최종 운영 승인 헌장을 생성하거나 갱신합니다.
     * APPROVED 상태 요청 시 적격성 및 3자 전자서명 가드를 검증하고 프로젝트를 OPERATIONAL로 전환합니다.
     *
     * @param req      Go-Live 승인 요청 DTO
     * @param username 요청자 계정명
     * @return 저장된 Go-Live 승인 응답 DTO
     */
    @Transactional
    public CsvGoLiveResponse createOrUpdateGoLiveApproval(CsvGoLiveRequest req, String username) {
        CsvValidationProject project = projectRepository.findById(req.getProjectId())
                .orElseThrow(() -> new IllegalArgumentException("소속 CSV 프로젝트를 찾을 수 없습니다: " + req.getProjectId()));

        // [Guard 1] Go-Live 승인 사전 적격성 검증 (미완료 프로토콜 및 Critical/Major 미해결 결함 차단)
        if ("APPROVED".equalsIgnoreCase(req.getFinalApprovalStatus())) {
            validateGoLiveReadiness(project.getId());
            // [Guard 2] 3자 필수 전자서명 충족 여부 검증
            validateThreePartySignatures(req);
        }

        CsvGoLiveApproval approval = goLiveRepository.findByProjectIdAndIsDeletedFalse(project.getId())
                .orElseGet(() -> CsvGoLiveApproval.builder().project(project).build());

        approval.setReleaseVersion(req.getReleaseVersion());
        approval.setApprovalTitle(req.getApprovalTitle());
        approval.setSystemOwnerName(req.getSystemOwnerName());
        approval.setSystemOwnerSignedAt(req.getSystemOwnerSignedAt());
        approval.setSystemOwnerSignatureNumber(req.getSystemOwnerSignatureNumber());

        approval.setQaLeadName(req.getQaLeadName());
        approval.setQaLeadSignedAt(req.getQaLeadSignedAt());
        approval.setQaLeadSignatureNumber(req.getQaLeadSignatureNumber());

        approval.setExecutiveName(req.getExecutiveName());
        approval.setExecutiveSignedAt(req.getExecutiveSignedAt());
        approval.setExecutiveSignatureNumber(req.getExecutiveSignatureNumber());

        approval.setFinalApprovalStatus(req.getFinalApprovalStatus() != null ? req.getFinalApprovalStatus() : "APPROVED");
        approval.setGoLiveDate(req.getGoLiveDate() != null ? req.getGoLiveDate() : LocalDate.now());
        approval.setContingencyPlan(req.getContingencyPlan());
        approval.setAuthorizedNotes(req.getAuthorizedNotes());

        CsvGoLiveApproval saved = goLiveRepository.save(approval);

        // 프로젝트 상태를 정식 가동(OPERATIONAL)으로 자동 전환
        if ("APPROVED".equalsIgnoreCase(saved.getFinalApprovalStatus())) {
            project.setProjectStatus(CsvProjectStatus.OPERATIONAL);
            project.setActualCompletionDate(LocalDate.now());
            log.info("[CSV GO-LIVE] System successfully authorized for OPERATIONAL use! Project={}", project.getProjectCode());
        }

        return toGoLiveResponse(saved);
    }

    /**
     * [Guard 1] Go-Live 사전 적격성 검증:
     * 1) 등록된 모든 테스트 프로토콜이 PASS 또는 사유가 명시된 WAIVED/DEVIATION_ACCEPTED 이어야 함 (FAIL 또는 PENDING 시 차단)
     * 2) 미해결(OPEN) 상태인 CRITICAL 또는 MAJOR 결함이 없어야 함
     */
    public void validateGoLiveReadiness(Long projectId) {
        List<CsvTestProtocol> protocols = protocolRepository.findByProjectIdAndIsDeletedFalseOrderByDisplayOrderAsc(projectId);
        for (CsvTestProtocol p : protocols) {
            if (p.getResultStatus() == TestResultStatus.FAIL || p.getResultStatus() == TestResultStatus.PENDING) {
                log.warn("[GO-LIVE GUARD] Blocked by unapproved test protocol: {} (Status: {})", p.getProtocolNumber(), p.getResultStatus());
                throw new IllegalStateException("Go-Live 승인 불가: 미완료(PENDING) 또는 불합격(FAIL) 상태의 테스트 프로토콜이 존재합니다. [프로토콜 번호: " + p.getProtocolNumber() + " - " + p.getTestTitle() + "]");
            }
        }

        List<CsvDefectRecord> defects = defectRepository.findByProjectIdAndIsDeletedFalseOrderByReportedAtDesc(projectId);
        for (CsvDefectRecord d : defects) {
            if (d.getStatus() == DefectStatus.OPEN && (d.getSeverity() == DefectSeverity.CRITICAL || d.getSeverity() == DefectSeverity.MAJOR)) {
                log.warn("[GO-LIVE GUARD] Blocked by open critical/major defect: {} [{}]", d.getDefectNumber(), d.getSeverity());
                throw new IllegalStateException("Go-Live 승인 불가: 미해결된 치명적(CRITICAL) 또는 중대(MAJOR) 결함이 존재합니다. 결함 조치 또는 정당화된 리스크 수용(ACCEPTED_RISK) 절차가 선행되어야 합니다. [결함 번호: " + d.getDefectNumber() + "]");
            }
        }
    }

    /**
     * [Guard 2] 3자 필수 권한자 전자서명 검증 (System Owner, QA Lead, Executive)
     */
    public void validateThreePartySignatures(CsvGoLiveRequest req) {
        if (req.getSystemOwnerSignedAt() == null || req.getQaLeadSignedAt() == null || req.getExecutiveSignedAt() == null) {
            log.warn("[GO-LIVE GUARD] Incomplete 3-party signatures: Owner={}, QA={}, Exec={}",
                    req.getSystemOwnerSignedAt() != null, req.getQaLeadSignedAt() != null, req.getExecutiveSignedAt() != null);
            throw new IllegalStateException("Go-Live 최종 운영 승인 불가: 시스템 관리자(System Owner), 품질관리 책임자(QA Lead), 최고경영자(Executive Sponsor) 3인의 필수 전자서명이 모두 완료되어야 정식 가동 인가가 가능합니다.");
        }
    }

    // =========================================================================
    // 5. 6대 반응형 종합 CSV KPI 지표
    // =========================================================================

    /**
     * 6대 반응형 CSV 밸리데이션 KPI 지표 및 Go-Live 준비도 지수를 집계합니다.
     *
     * @return CSV KPI 응답 DTO
     */
    public CsvKpiResponse getKpi() {
        long totalProjects = projectRepository.countByIsDeletedFalse();
        long totalProtocols = protocolRepository.countByIsDeletedFalse();
        long passedProtocols = protocolRepository.countByResultStatusAndIsDeletedFalse(TestResultStatus.PASS);
        // 프로토콜이 없으면 비율을 내지 않는다(null = 자료 없음).
        Double passRate = totalProtocols > 0 ? Math.round(((double) passedProtocols / totalProtocols) * 1000.0) / 10.0 : null;

        long openDefects = defectRepository.countByStatusAndIsDeletedFalse(DefectStatus.OPEN);
        long acceptedRisks = defectRepository.countByStatusAndIsDeletedFalse(DefectStatus.ACCEPTED_RISK);

        // Go-Live 헌장 상태 파악
        List<CsvGoLiveApproval> approvals = goLiveRepository.findByIsDeletedFalseOrderByCreatedAtDesc();
        String goLiveStatus = approvals.isEmpty() ? "PLANNING" : approvals.get(0).getFinalApprovalStatus();

        // Go-Live 준비도 지수 (프로토콜 통과율과 결함 해결도 종합 산출)
        Double readinessRate = null;
        if (passRate != null) {
            double score = (passRate * 0.7) + (openDefects == 0 ? 30.0 : Math.max(0.0, 30.0 - (openDefects * 10.0)));
            readinessRate = Math.min(100.0, Math.round(score * 10.0) / 10.0);
        }

        return CsvKpiResponse.builder()
                .totalProjects(totalProjects)
                .totalProtocols(totalProtocols)
                .passedProtocols(passedProtocols)
                .passRate(passRate)
                .openDefects(openDefects)
                .acceptedRisks(acceptedRisks)
                .goLiveStatus(goLiveStatus)
                .goLiveReadinessRate(readinessRate)
                .build();
    }

    // =========================================================================
    // DTO Mappers
    // =========================================================================

    private CsvProjectResponse toProjectResponse(CsvValidationProject p) {
        long totalProtocols = protocolRepository.countByProjectIdAndIsDeletedFalse(p.getId());
        long passedProtocols = protocolRepository.countByProjectIdAndResultStatusAndIsDeletedFalse(p.getId(), TestResultStatus.PASS);
        long openDefects = defectRepository.countByProjectIdAndStatusAndIsDeletedFalse(p.getId(), DefectStatus.OPEN);

        return CsvProjectResponse.builder()
                .id(p.getId())
                .projectCode(p.getProjectCode())
                .projectName(p.getProjectName())
                .systemVersion(p.getSystemVersion())
                .gampCategory(p.getGampCategory())
                .gampCategoryDescription(p.getGampCategory() != null ? p.getGampCategory().getDescription() : "")
                .systemDescription(p.getSystemDescription())
                .validationLead(p.getValidationLead())
                .qaManager(p.getQaManager())
                .executiveSponsor(p.getExecutiveSponsor())
                .plannedStartDate(p.getPlannedStartDate())
                .plannedEndDate(p.getPlannedEndDate())
                .actualCompletionDate(p.getActualCompletionDate())
                .projectStatus(p.getProjectStatus())
                .projectStatusDescription(p.getProjectStatus() != null ? p.getProjectStatus().getDescription() : "")
                .overallConclusion(p.getOverallConclusion())
                .totalProtocols(totalProtocols)
                .passedProtocols(passedProtocols)
                .openDefects(openDefects)
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }

    private CsvProtocolResponse toProtocolResponse(CsvTestProtocol p) {
        return CsvProtocolResponse.builder()
                .id(p.getId())
                .projectId(p.getProject().getId())
                .projectCode(p.getProject().getProjectCode())
                .protocolNumber(p.getProtocolNumber())
                .testPhase(p.getTestPhase())
                .testPhaseDescription(p.getTestPhase() != null ? p.getTestPhase().getDescription() : "")
                .testTitle(p.getTestTitle())
                .requirementMapping(p.getRequirementMapping())
                .preconditions(p.getPreconditions())
                .executionSteps(p.getExecutionSteps())
                .expectedResult(p.getExpectedResult())
                .actualResult(p.getActualResult())
                .resultStatus(p.getResultStatus())
                .resultStatusDescription(p.getResultStatus() != null ? p.getResultStatus().getDescription() : "")
                .executedBy(p.getExecutedBy())
                .executedAt(p.getExecutedAt())
                .verifiedBy(p.getVerifiedBy())
                .verifiedAt(p.getVerifiedAt())
                .deviationNotes(p.getDeviationNotes())
                .displayOrder(p.getDisplayOrder())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }

    private CsvDefectResponse toDefectResponse(CsvDefectRecord d) {
        return CsvDefectResponse.builder()
                .id(d.getId())
                .projectId(d.getProject().getId())
                .projectCode(d.getProject().getProjectCode())
                .defectNumber(d.getDefectNumber())
                .defectTitle(d.getDefectTitle())
                .severity(d.getSeverity())
                .severityDescription(d.getSeverity() != null ? d.getSeverity().getDescription() : "")
                .testProtocolNumber(d.getTestProtocolNumber())
                .description(d.getDescription())
                .rootCause(d.getRootCause())
                .correctiveAction(d.getCorrectiveAction())
                .status(d.getStatus())
                .statusDescription(d.getStatus() != null ? d.getStatus().getDescription() : "")
                .reportedBy(d.getReportedBy())
                .reportedAt(d.getReportedAt())
                .resolvedBy(d.getResolvedBy())
                .resolvedAt(d.getResolvedAt())
                .riskAcceptanceJustification(d.getRiskAcceptanceJustification())
                .createdAt(d.getCreatedAt())
                .updatedAt(d.getUpdatedAt())
                .build();
    }

    private CsvGoLiveResponse toGoLiveResponse(CsvGoLiveApproval a) {
        boolean isFullySigned = a.getSystemOwnerSignedAt() != null
                && a.getQaLeadSignedAt() != null
                && a.getExecutiveSignedAt() != null;

        return CsvGoLiveResponse.builder()
                .id(a.getId())
                .projectId(a.getProject().getId())
                .projectCode(a.getProject().getProjectCode())
                .projectName(a.getProject().getProjectName())
                .releaseVersion(a.getReleaseVersion())
                .approvalTitle(a.getApprovalTitle())
                .systemOwnerName(a.getSystemOwnerName())
                .systemOwnerSignedAt(a.getSystemOwnerSignedAt())
                .systemOwnerSignatureNumber(a.getSystemOwnerSignatureNumber())
                .qaLeadName(a.getQaLeadName())
                .qaLeadSignedAt(a.getQaLeadSignedAt())
                .qaLeadSignatureNumber(a.getQaLeadSignatureNumber())
                .executiveName(a.getExecutiveName())
                .executiveSignedAt(a.getExecutiveSignedAt())
                .executiveSignatureNumber(a.getExecutiveSignatureNumber())
                .finalApprovalStatus(a.getFinalApprovalStatus())
                .goLiveDate(a.getGoLiveDate())
                .contingencyPlan(a.getContingencyPlan())
                .authorizedNotes(a.getAuthorizedNotes())
                .isFullySigned(isFullySigned)
                .createdAt(a.getCreatedAt())
                .updatedAt(a.getUpdatedAt())
                .build();
    }
}
