package com.example.ims.service;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.QualityAgreementRepository;
import com.example.ims.repository.SupplierEvaluationRepository;
import com.example.ims.repository.SupplierQualificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 공급업체 품질 관리(ASL 적격성, 정기 종합평가, 품질보증협약서 QAA) 통합 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * 승인 공급업체 목록(ASL) 적격성 마스터, 정기 종합평가(품질/납기/준수/서비스) 및 품질보증협약서(QAA)의 CRUD, 상태 전이 및 KPI 집계를 처리합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>공급업체 적격성 마스터 검색, 등록, 수정, 논리 삭제 및 승인 상태 전이({@link #transitionStatus})</li>
 *   <li>공급업체 정기 종합평가 등록 시 총점/등급 계산 및 마스터 등급·승인 상태 자동 동기화</li>
 *   <li>품질보증협약서(QAA) 체결·만료일 기반 상태 자동 갱신 및 관리</li>
 *   <li>공급업체 관리 6대 핵심 KPI 통계 집계({@link #getSupplierKpis})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>조회 메서드는 {@code @Transactional(readOnly = true)}, 변경 메서드는 {@code @Transactional}을 적용합니다.</li>
 *   <li>{@link #searchQualifications}는 {@code lower(bytea)} 오류 방지를 위해 검색어를 Java 단에서 소문자 LIKE 패턴으로 변환합니다.</li>
 *   <li>식별코드/협약서번호 자동 채번 메서드({@code createQualification}, {@code createAgreement})는 {@code synchronized}로 채번 경합을 방지합니다.</li>
 *   <li>모든 삭제는 논리 삭제(Soft Delete)로 처리하며 {@link AuditLogService}에 이력을 기록합니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link SupplierQualificationRepository}, {@link SupplierEvaluationRepository},
 * {@link QualityAgreementRepository}, {@link ManufacturerRepository}, {@link AuditLogService}
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupplierManagementService {

    private final SupplierQualificationRepository qualificationRepository;
    private final SupplierEvaluationRepository evaluationRepository;
    private final QualityAgreementRepository agreementRepository;
    private final ManufacturerRepository manufacturerRepository;
    private final AuditLogService auditLogService;

    // =========================================================================
    // 1. 공급업체 품질 적격성 마스터 (Supplier Qualifications - ASL)
    // =========================================================================

    /**
     * 승인 상태, 등급, 유형 및 키워드 조건으로 공급업체 적격성 목록을 페이징 검색합니다.
     *
     * @param status   승인 상태 필터 (선택)
     * @param grade    공급업체 등급 필터 (선택)
     * @param type     공급업체 유형 필터 (선택)
     * @param keyword  검색 키워드 (선택)
     * @param pageable 페이징 및 정렬 정보
     * @return 페이징된 공급업체 적격성 응답 DTO
     */
    @Transactional(readOnly = true)
    public Page<SupplierQualificationResponse> searchQualifications(
            SupplierApprovalStatus status,
            SupplierGrade grade,
            SupplierType type,
            String keyword,
            Pageable pageable) {
        String keywordPattern = (keyword == null || keyword.isBlank())
                ? null
                : "%" + keyword.trim().toLowerCase() + "%";
        return qualificationRepository.searchQualifications(status, grade, type, keywordPattern, pageable)
                .map(SupplierQualificationResponse::fromEntity);
    }

    /**
     * 공급업체 적격성 단건 상세 정보를 조회합니다.
     *
     * @param id 공급업체 적격성 ID
     * @return 공급업체 적격성 응답 DTO
     * @throws IllegalArgumentException 해당 정보가 존재하지 않는 경우
     */
    @Transactional(readOnly = true)
    public SupplierQualificationResponse getQualificationById(Long id) {
        SupplierQualification qual = qualificationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 공급업체 자격 정보를 찾을 수 없습니다. ID: " + id));
        return SupplierQualificationResponse.fromEntity(qual);
    }

    /**
     * 신규 공급업체 적격성 마스터를 등록합니다. 식별코드 미입력 시 월별 순번 코드를 자동 생성합니다.
     *
     * @param request  등록 요청 DTO
     * @param username 등록자 사용자명
     * @return 생성된 공급업체 적격성 응답 DTO
     * @throws IllegalArgumentException 제조사 미존재 또는 식별코드 중복 시
     */
    @Transactional
    public synchronized SupplierQualificationResponse createQualification(SupplierQualificationRequest request, String username) {
        Manufacturer manufacturer = manufacturerRepository.findById(request.getManufacturerId())
                .orElseThrow(() -> new IllegalArgumentException("해당 제조사를 찾을 수 없습니다. ID: " + request.getManufacturerId()));

        String code = request.getSupplierCode();
        if (code == null || code.isBlank()) {
            code = generateNextSupplierCode();
        } else if (qualificationRepository.existsBySupplierCode(code)) {
            throw new IllegalArgumentException("이미 사용 중인 공급업체 식별코드입니다: " + code);
        }

        SupplierQualification qual = SupplierQualification.builder()
                .supplierCode(code)
                .manufacturer(manufacturer)
                .supplierType(request.getSupplierType() != null ? request.getSupplierType() : SupplierType.RAW_MATERIAL)
                .approvalStatus(request.getApprovalStatus() != null ? request.getApprovalStatus() : SupplierApprovalStatus.PENDING_QUALIFICATION)
                .supplierGrade(request.getSupplierGrade() != null ? request.getSupplierGrade() : SupplierGrade.GRADE_B)
                .riskLevel(request.getRiskLevel() != null ? request.getRiskLevel() : "MEDIUM")
                .isoCertifications(request.getIsoCertifications())
                .businessRegistrationNumber(request.getBusinessRegistrationNumber())
                .initialApprovalDate(request.getInitialApprovalDate())
                .lastAuditDate(request.getLastAuditDate())
                .nextEvaluationDate(request.getNextEvaluationDate())
                .scopeOfSupply(request.getScopeOfSupply())
                .qualificationNotes(request.getQualificationNotes())
                .approvedBy(request.getApprovedBy())
                .createdBy(username)
                .updatedBy(username)
                .build();

        SupplierQualification saved = qualificationRepository.save(qual);
        auditLogService.logAction(username, "CREATE", "SUPPLIER_QUALIFICATION: " + saved.getSupplierCode(), "공급업체 적격성 신규 등록: " + saved.getSupplierCode());
        return SupplierQualificationResponse.fromEntity(saved);
    }

    /**
     * 기존 공급업체 적격성 마스터 정보를 수정합니다.
     *
     * @param id       공급업체 적격성 ID
     * @param request  수정 요청 DTO
     * @param username 수정자 사용자명
     * @return 수정된 공급업체 적격성 응답 DTO
     * @throws IllegalArgumentException 적격성 정보 또는 제조사가 존재하지 않는 경우
     */
    @Transactional
    public SupplierQualificationResponse updateQualification(Long id, SupplierQualificationRequest request, String username) {
        SupplierQualification qual = qualificationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 공급업체 자격 정보를 찾을 수 없습니다. ID: " + id));

        if (request.getManufacturerId() != null && !request.getManufacturerId().equals(qual.getManufacturer().getId())) {
            Manufacturer manufacturer = manufacturerRepository.findById(request.getManufacturerId())
                    .orElseThrow(() -> new IllegalArgumentException("해당 제조사를 찾을 수 없습니다. ID: " + request.getManufacturerId()));
            qual.setManufacturer(manufacturer);
        }

        if (request.getSupplierType() != null) qual.setSupplierType(request.getSupplierType());
        if (request.getApprovalStatus() != null) qual.setApprovalStatus(request.getApprovalStatus());
        if (request.getSupplierGrade() != null) qual.setSupplierGrade(request.getSupplierGrade());
        if (request.getRiskLevel() != null) qual.setRiskLevel(request.getRiskLevel());
        qual.setIsoCertifications(request.getIsoCertifications());
        qual.setBusinessRegistrationNumber(request.getBusinessRegistrationNumber());
        qual.setInitialApprovalDate(request.getInitialApprovalDate());
        qual.setLastAuditDate(request.getLastAuditDate());
        qual.setNextEvaluationDate(request.getNextEvaluationDate());
        qual.setScopeOfSupply(request.getScopeOfSupply());
        qual.setQualificationNotes(request.getQualificationNotes());
        qual.setApprovedBy(request.getApprovedBy());
        qual.setUpdatedBy(username);

        auditLogService.logAction(username, "UPDATE", "SUPPLIER_QUALIFICATION: " + qual.getSupplierCode(), "공급업체 적격성 정보 수정: " + qual.getSupplierCode());
        return SupplierQualificationResponse.fromEntity(qual);
    }

    /**
     * 공급업체 적격성 마스터를 논리 삭제(Soft Delete) 처리합니다.
     *
     * @param id       공급업체 적격성 ID
     * @param username 삭제 요청자 사용자명
     * @throws IllegalArgumentException 해당 정보가 존재하지 않는 경우
     */
    @Transactional
    public void deleteQualification(Long id, String username) {
        SupplierQualification qual = qualificationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 공급업체 자격 정보를 찾을 수 없습니다. ID: " + id));
        qual.setDeleted(true);
        qual.setDeletedAt(LocalDateTime.now());
        qual.setUpdatedBy(username);
        auditLogService.logAction(username, "DELETE", "SUPPLIER_QUALIFICATION: " + qual.getSupplierCode(), "공급업체 적격성 삭제 처리(Soft Delete): " + qual.getSupplierCode());
    }

    /**
     * 공급업체의 승인 상태를 전이하고 최초 승인 시 승인일자를 자동 기록합니다.
     *
     * @param id         공급업체 적격성 ID
     * @param newStatus  변경할 승인 상태
     * @param approvedBy 승인자명 (선택)
     * @param username   처리자 사용자명
     * @return 상태가 변경된 공급업체 적격성 응답 DTO
     * @throws IllegalArgumentException 해당 정보가 존재하지 않는 경우
     */
    @Transactional
    public SupplierQualificationResponse transitionStatus(Long id, SupplierApprovalStatus newStatus, String approvedBy, String username) {
        SupplierQualification qual = qualificationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 공급업체 자격 정보를 찾을 수 없습니다. ID: " + id));
        qual.setApprovalStatus(newStatus);
        if (approvedBy != null && !approvedBy.isBlank()) {
            qual.setApprovedBy(approvedBy);
        }
        if (newStatus == SupplierApprovalStatus.APPROVED && qual.getInitialApprovalDate() == null) {
            qual.setInitialApprovalDate(LocalDate.now());
        }
        qual.setUpdatedBy(username);
        auditLogService.logAction(username, "STATUS_CHANGE", "SUPPLIER_QUALIFICATION: " + qual.getSupplierCode(), "공급업체 승인상태 변경: " + newStatus);
        return SupplierQualificationResponse.fromEntity(qual);
    }

    private String generateNextSupplierCode() {
        String prefix = "SUP-" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM")) + "-";
        Optional<SupplierQualification> top = qualificationRepository.findTopByOrderBySupplierCodeDesc();
        int seq = 1;
        if (top.isPresent() && top.get().getSupplierCode() != null && top.get().getSupplierCode().startsWith(prefix)) {
            try {
                String sub = top.get().getSupplierCode().substring(prefix.length());
                seq = Integer.parseInt(sub) + 1;
            } catch (NumberFormatException ignored) {}
        }
        return String.format("%s%03d", prefix, seq);
    }

    // =========================================================================
    // 2. 공급업체 정기 종합평가 (Supplier Performance Evaluations)
    // =========================================================================

    /**
     * 공급업체 정기 종합평가 이력을 조건별로 페이징 검색합니다.
     *
     * @param qualificationId 공급업체 적격성 ID 필터 (선택)
     * @param year            평가 연도 필터 (선택)
     * @param period          평가 주기 필터 (선택)
     * @param grade           평가 등급 필터 (선택)
     * @param keyword         검색 키워드 (선택)
     * @param pageable        페이징 및 정렬 정보
     * @return 페이징된 공급업체 평가 응답 DTO
     */
    @Transactional(readOnly = true)
    public Page<SupplierEvaluationResponse> searchEvaluations(
            Long qualificationId,
            Integer year,
            EvaluationPeriod period,
            SupplierGrade grade,
            String keyword,
            Pageable pageable) {
        return evaluationRepository.searchEvaluations(qualificationId, year, period, grade, keyword, pageable)
                .map(SupplierEvaluationResponse::fromEntity);
    }

    /**
     * 특정 공급업체의 전체 평가 이력을 평가일 내림차순으로 조회합니다.
     *
     * @param qualificationId 공급업체 적격성 ID
     * @return 공급업체 평가 응답 DTO 목록
     */
    @Transactional(readOnly = true)
    public List<SupplierEvaluationResponse> getEvaluationsByQualificationId(Long qualificationId) {
        return evaluationRepository.findByQualificationIdOrderByEvaluationDateDesc(qualificationId).stream()
                .map(SupplierEvaluationResponse::fromEntity)
                .toList();
    }

    /**
     * 공급업체 정기 종합평가를 등록하고, 산출된 등급에 따라 공급업체 마스터의 등급·승인 상태를 자동 동기화합니다.
     *
     * @param request  평가 등록 요청 DTO
     * @param username 작성자 사용자명
     * @return 저장된 공급업체 평가 응답 DTO
     * @throws IllegalArgumentException 공급업체 적격성 정보가 존재하지 않는 경우
     */
    @Transactional
    public SupplierEvaluationResponse createEvaluation(SupplierEvaluationRequest request, String username) {
        SupplierQualification qual = qualificationRepository.findById(request.getQualificationId())
                .orElseThrow(() -> new IllegalArgumentException("해당 공급업체 자격 정보를 찾을 수 없습니다. ID: " + request.getQualificationId()));

        SupplierEvaluation eval = SupplierEvaluation.builder()
                .qualification(qual)
                .evaluationYear(request.getEvaluationYear())
                .evaluationPeriod(request.getEvaluationPeriod() != null ? request.getEvaluationPeriod() : EvaluationPeriod.ANNUAL)
                .qualityScore(request.getQualityScore())
                .deliveryScore(request.getDeliveryScore())
                .complianceScore(request.getComplianceScore())
                .serviceScore(request.getServiceScore())
                .evaluationDate(request.getEvaluationDate())
                .evaluatorName(request.getEvaluatorName())
                .evaluatorDepartment(request.getEvaluatorDepartment())
                .evaluationSummary(request.getEvaluationSummary())
                .correctiveActionRequired(request.getCorrectiveActionRequired())
                .actionDetails(request.getActionDetails())
                .capaId(request.getCapaId())
                .createdBy(username)
                .updatedBy(username)
                .build();

        eval.calculateTotalAndGrade();
        SupplierEvaluation saved = evaluationRepository.save(eval);

        // 공급업체 마스터의 최근 감사일자 및 등급 자동 동기화
        qual.setSupplierGrade(saved.getEvaluationGrade());
        qual.setLastAuditDate(saved.getEvaluationDate());
        if (saved.getEvaluationGrade() == SupplierGrade.GRADE_D) {
            qual.setApprovalStatus(SupplierApprovalStatus.DISQUALIFIED);
        } else if (saved.getEvaluationGrade() == SupplierGrade.GRADE_C && qual.getApprovalStatus() == SupplierApprovalStatus.APPROVED) {
            qual.setApprovalStatus(SupplierApprovalStatus.CONDITIONALLY_APPROVED);
        }

        auditLogService.logAction(username, "CREATE", "SUPPLIER_EVALUATION: " + qual.getSupplierCode(), 
                String.format("공급업체 종합평가 등록: %d년 %s 총점 %d점 (%s)", 
                        saved.getEvaluationYear(), saved.getEvaluationPeriod(), saved.getTotalScore(), saved.getEvaluationGrade()));
        return SupplierEvaluationResponse.fromEntity(saved);
    }

    /**
     * 기존 공급업체 평가 기록을 수정하고 총점 및 등급을 재계산합니다.
     *
     * @param id       평가 ID
     * @param request  수정 요청 DTO
     * @param username 수정자 사용자명
     * @return 수정된 공급업체 평가 응답 DTO
     * @throws IllegalArgumentException 평가 기록이 존재하지 않는 경우
     */
    @Transactional
    public SupplierEvaluationResponse updateEvaluation(Long id, SupplierEvaluationRequest request, String username) {
        SupplierEvaluation eval = evaluationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 평가 기록을 찾을 수 없습니다. ID: " + id));

        if (request.getEvaluationYear() != null) eval.setEvaluationYear(request.getEvaluationYear());
        if (request.getEvaluationPeriod() != null) eval.setEvaluationPeriod(request.getEvaluationPeriod());
        if (request.getQualityScore() != null) eval.setQualityScore(request.getQualityScore());
        if (request.getDeliveryScore() != null) eval.setDeliveryScore(request.getDeliveryScore());
        if (request.getComplianceScore() != null) eval.setComplianceScore(request.getComplianceScore());
        if (request.getServiceScore() != null) eval.setServiceScore(request.getServiceScore());
        if (request.getEvaluationDate() != null) eval.setEvaluationDate(request.getEvaluationDate());
        if (request.getEvaluatorName() != null) eval.setEvaluatorName(request.getEvaluatorName());
        eval.setEvaluatorDepartment(request.getEvaluatorDepartment());
        eval.setEvaluationSummary(request.getEvaluationSummary());
        eval.setCorrectiveActionRequired(request.getCorrectiveActionRequired());
        eval.setActionDetails(request.getActionDetails());
        eval.setCapaId(request.getCapaId());
        eval.setUpdatedBy(username);

        eval.calculateTotalAndGrade();

        auditLogService.logAction(username, "UPDATE", "SUPPLIER_EVALUATION: " + eval.getId(), "공급업체 평가 정보 수정: ID " + id);
        return SupplierEvaluationResponse.fromEntity(eval);
    }

    /**
     * 공급업체 평가 기록을 논리 삭제(Soft Delete) 처리합니다.
     *
     * @param id       평가 ID
     * @param username 삭제 요청자 사용자명
     * @throws IllegalArgumentException 평가 기록이 존재하지 않는 경우
     */
    @Transactional
    public void deleteEvaluation(Long id, String username) {
        SupplierEvaluation eval = evaluationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 평가 기록을 찾을 수 없습니다. ID: " + id));
        eval.setDeleted(true);
        eval.setDeletedAt(LocalDateTime.now());
        eval.setUpdatedBy(username);
        auditLogService.logAction(username, "DELETE", "SUPPLIER_EVALUATION: " + eval.getId(), "공급업체 평가 기록 삭제 처리: ID " + id);
    }

    // =========================================================================
    // 3. 품질협약서 (Quality Assurance Agreement - QAA)
    // =========================================================================

    /**
     * 품질보증협약서(QAA) 목록을 상태, 유형 및 키워드 조건으로 페이징 검색합니다.
     *
     * @param status   협약 상태 필터 (선택)
     * @param type     협약 유형 필터 (선택)
     * @param keyword  검색 키워드 (선택)
     * @param pageable 페이징 및 정렬 정보
     * @return 페이징된 품질협약서 응답 DTO
     */
    @Transactional(readOnly = true)
    public Page<QualityAgreementResponse> searchAgreements(
            AgreementStatus status,
            AgreementType type,
            String keyword,
            Pageable pageable) {
        return agreementRepository.searchAgreements(status, type, keyword, pageable)
                .map(QualityAgreementResponse::fromEntity);
    }

    /**
     * 품질보증협약서(QAA) 단건 상세 정보를 조회합니다.
     *
     * @param id 품질협약서 ID
     * @return 품질협약서 응답 DTO
     * @throws IllegalArgumentException 협약서가 존재하지 않는 경우
     */
    @Transactional(readOnly = true)
    public QualityAgreementResponse getAgreementById(Long id) {
        QualityAgreement agreement = agreementRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 품질협약서를 찾을 수 없습니다. ID: " + id));
        return QualityAgreementResponse.fromEntity(agreement);
    }

    /**
     * 신규 품질보증협약서(QAA)를 등록하고 발효·만료일자 기준으로 협약 상태를 자동 갱신합니다.
     *
     * @param request  협약서 등록 요청 DTO
     * @param username 작성자 사용자명
     * @return 저장된 품질협약서 응답 DTO
     * @throws IllegalArgumentException 제조사 미존재 또는 협약번호 중복 시
     */
    @Transactional
    public synchronized QualityAgreementResponse createAgreement(QualityAgreementRequest request, String username) {
        Manufacturer manufacturer = manufacturerRepository.findById(request.getManufacturerId())
                .orElseThrow(() -> new IllegalArgumentException("해당 제조사를 찾을 수 없습니다. ID: " + request.getManufacturerId()));

        SupplierQualification qualification = null;
        if (request.getQualificationId() != null) {
            qualification = qualificationRepository.findById(request.getQualificationId()).orElse(null);
        }

        String number = request.getAgreementNumber();
        if (number == null || number.isBlank()) {
            number = generateNextAgreementNumber();
        } else if (agreementRepository.existsByAgreementNumber(number)) {
            throw new IllegalArgumentException("이미 사용 중인 품질협약서 번호입니다: " + number);
        }

        QualityAgreement agreement = QualityAgreement.builder()
                .agreementNumber(number)
                .manufacturer(manufacturer)
                .qualification(qualification)
                .title(request.getTitle())
                .agreementType(request.getAgreementType() != null ? request.getAgreementType() : AgreementType.CONTRACT_MANUFACTURING)
                .effectiveDate(request.getEffectiveDate())
                .expiryDate(request.getExpiryDate())
                .retentionExpiryDate(request.getRetentionExpiryDate())
                .autoRenewal(request.getAutoRenewal())
                .renewalNoticeDays(request.getRenewalNoticeDays() != null ? request.getRenewalNoticeDays() : 60)
                .agreementStatus(request.getAgreementStatus() != null ? request.getAgreementStatus() : AgreementStatus.ACTIVE)
                .changeNotificationObligation(request.getChangeNotificationObligation())
                .auditRightsConfirmed(request.getAuditRightsConfirmed())
                .agreementDocUrl(request.getAgreementDocUrl())
                .documentFileName(request.getDocumentFileName())
                .notes(request.getNotes())
                .createdBy(username)
                .updatedBy(username)
                .build();

        agreement.updateStatusByDate(LocalDate.now());
        QualityAgreement saved = agreementRepository.save(agreement);

        auditLogService.logAction(username, "CREATE", "QUALITY_AGREEMENT: " + saved.getAgreementNumber(), "품질보증협약서(QAA) 신규 체결 등록: " + saved.getAgreementNumber());
        return QualityAgreementResponse.fromEntity(saved);
    }

    /**
     * 기존 품질보증협약서(QAA) 정보를 수정하고 일자 기준 협약 상태를 재계산합니다.
     *
     * @param id       품질협약서 ID
     * @param request  수정 요청 DTO
     * @param username 수정자 사용자명
     * @return 수정된 품질협약서 응답 DTO
     * @throws IllegalArgumentException 협약서 또는 제조사가 존재하지 않는 경우
     */
    @Transactional
    public QualityAgreementResponse updateAgreement(Long id, QualityAgreementRequest request, String username) {
        QualityAgreement agreement = agreementRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 품질협약서를 찾을 수 없습니다. ID: " + id));

        if (request.getManufacturerId() != null && !request.getManufacturerId().equals(agreement.getManufacturer().getId())) {
            Manufacturer manufacturer = manufacturerRepository.findById(request.getManufacturerId())
                    .orElseThrow(() -> new IllegalArgumentException("해당 제조사를 찾을 수 없습니다. ID: " + request.getManufacturerId()));
            agreement.setManufacturer(manufacturer);
        }

        if (request.getQualificationId() != null) {
            SupplierQualification qual = qualificationRepository.findById(request.getQualificationId()).orElse(null);
            agreement.setQualification(qual);
        }

        if (request.getTitle() != null) agreement.setTitle(request.getTitle());
        if (request.getAgreementType() != null) agreement.setAgreementType(request.getAgreementType());
        if (request.getEffectiveDate() != null) agreement.setEffectiveDate(request.getEffectiveDate());
        if (request.getExpiryDate() != null) agreement.setExpiryDate(request.getExpiryDate());
        if (request.getRetentionExpiryDate() != null) agreement.setRetentionExpiryDate(request.getRetentionExpiryDate());
        if (request.getAutoRenewal() != null) agreement.setAutoRenewal(request.getAutoRenewal());
        if (request.getRenewalNoticeDays() != null) agreement.setRenewalNoticeDays(request.getRenewalNoticeDays());
        if (request.getAgreementStatus() != null) agreement.setAgreementStatus(request.getAgreementStatus());
        agreement.setChangeNotificationObligation(request.getChangeNotificationObligation());
        agreement.setAuditRightsConfirmed(request.getAuditRightsConfirmed());
        agreement.setAgreementDocUrl(request.getAgreementDocUrl());
        agreement.setDocumentFileName(request.getDocumentFileName());
        agreement.setNotes(request.getNotes());
        agreement.setUpdatedBy(username);

        agreement.updateStatusByDate(LocalDate.now());

        auditLogService.logAction(username, "UPDATE", "QUALITY_AGREEMENT: " + agreement.getAgreementNumber(), "품질보증협약서(QAA) 수정: " + agreement.getAgreementNumber());
        return QualityAgreementResponse.fromEntity(agreement);
    }

    /**
     * 품질보증협약서(QAA)를 논리 삭제(Soft Delete) 처리합니다.
     *
     * @param id       품질협약서 ID
     * @param username 삭제 요청자 사용자명
     * @throws IllegalArgumentException 협약서가 존재하지 않는 경우
     */
    @Transactional
    public void deleteAgreement(Long id, String username) {
        QualityAgreement agreement = agreementRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("해당 품질협약서를 찾을 수 없습니다. ID: " + id));
        agreement.setDeleted(true);
        agreement.setDeletedAt(LocalDateTime.now());
        agreement.setUpdatedBy(username);
        auditLogService.logAction(username, "DELETE", "QUALITY_AGREEMENT: " + agreement.getAgreementNumber(), "품질보증협약서 삭제 처리(Soft Delete): " + agreement.getAgreementNumber());
    }

    private String generateNextAgreementNumber() {
        String prefix = "QAA-" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM")) + "-";
        Optional<QualityAgreement> top = agreementRepository.findTopByOrderByAgreementNumberDesc();
        int seq = 1;
        if (top.isPresent() && top.get().getAgreementNumber() != null && top.get().getAgreementNumber().startsWith(prefix)) {
            try {
                String sub = top.get().getAgreementNumber().substring(prefix.length());
                seq = Integer.parseInt(sub) + 1;
            } catch (NumberFormatException ignored) {}
        }
        return String.format("%s%03d", prefix, seq);
    }

    // =========================================================================
    // 4. 공급업체 관리 6대 핵심 KPI 통계 단일 쿼리 집계
    // =========================================================================

    /**
     * 공급업체 관리 6대 핵심 KPI(전체/승인/조건부 승인 수, QAA 준수율, 30일 이내 만료 예정 건수, 평균 평가점수 및 분포)를 집계합니다.
     *
     * @return 공급업체 KPI 응답 DTO
     */
    @Transactional(readOnly = true)
    public SupplierKpiResponse getSupplierKpis() {
        long totalSuppliers = qualificationRepository.count();
        long approvedSuppliers = qualificationRepository.countByApprovalStatus(SupplierApprovalStatus.APPROVED);
        long conditionalSuppliers = qualificationRepository.countByApprovalStatus(SupplierApprovalStatus.CONDITIONALLY_APPROVED);

        // QAA 준수율: 활성 협약 체결 공급업체 / 전체 공급업체
        long activeMfrCount = agreementRepository.countDistinctActiveManufacturers();
        double qaaComplianceRate = totalSuppliers > 0 
                ? Math.min(100.0, Math.round(((double) activeMfrCount / totalSuppliers) * 1000.0) / 10.0) 
                : 0.0;

        // 30일 이내 만료 예정 QAA 건수
        long expiringSoon = agreementRepository.countExpiringSoon(LocalDate.now().plusDays(30));

        // 평균 공급업체 평가점수
        Double avgScore = evaluationRepository.calculateAverageTotalScore();
        double averageEvaluationScore = avgScore != null ? Math.round(avgScore * 10.0) / 10.0 : 0.0;

        // 상태별 분포
        Map<String, Long> statusDistribution = new HashMap<>();
        for (Object[] row : qualificationRepository.countByApprovalStatus()) {
            if (row[0] != null) {
                statusDistribution.put(row[0].toString(), (Long) row[1]);
            }
        }

        // 등급별 분포
        Map<String, Long> gradeDistribution = new HashMap<>();
        for (Object[] row : qualificationRepository.countBySupplierGrade()) {
            if (row[0] != null) {
                gradeDistribution.put(row[0].toString(), (Long) row[1]);
            }
        }

        // 유형별 분포
        Map<String, Long> typeDistribution = new HashMap<>();
        for (Object[] row : qualificationRepository.countBySupplierType()) {
            if (row[0] != null) {
                typeDistribution.put(row[0].toString(), (Long) row[1]);
            }
        }

        // 협약 상태별 분포
        Map<String, Long> agreementStatusDistribution = new HashMap<>();
        for (Object[] row : agreementRepository.countByAgreementStatus()) {
            if (row[0] != null) {
                agreementStatusDistribution.put(row[0].toString(), (Long) row[1]);
            }
        }

        return SupplierKpiResponse.builder()
                .totalSuppliers(totalSuppliers)
                .approvedSuppliers(approvedSuppliers)
                .conditionalSuppliers(conditionalSuppliers)
                .qaaComplianceRate(qaaComplianceRate)
                .qaaExpiringSoonCount(expiringSoon)
                .averageEvaluationScore(averageEvaluationScore)
                .statusDistribution(statusDistribution)
                .gradeDistribution(gradeDistribution)
                .typeDistribution(typeDistribution)
                .agreementStatusDistribution(agreementStatusDistribution)
                .build();
    }
}
