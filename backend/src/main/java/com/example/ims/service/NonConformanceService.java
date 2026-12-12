package com.example.ims.service;

import com.example.ims.dto.*;
import com.example.ims.entity.*;
import com.example.ims.repository.NcrActionItemRepository;
import com.example.ims.repository.NonConformanceReportRepository;
import com.example.ims.repository.WmsInboundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 부적합품 관리 및 출하승인 게이트 서비스 (NonConformanceService).
 *
 * <p>[기능 정의]
 * ISO 13485:2016 §8.3, ISO 22716:2007 §8.4 및 21 CFR 820.90 규격에 따라 부적합 보고서(NCR) 수명주기,
 * 원인 조사, 처리 방안(Disposition) 승인, 조치 과제(Action Item) 및 출하 적격성 게이트를 관리한다.</p>
 *
 * <p>[주요 역할]
 * - 6대 핵심 반응형 NCR KPI 집계 및 다차원 검색(키워드/단계/심각도/상태/격리상태/기간)
 * - 신규 NCR 등록, 입고 불합격 건 기반 원클릭 NCR 생성 및 자동 채번({@code NCR-YYYYMM-NNN})
 * - 원인 조사(5-Why/어골도), 처리방안(특채/재작업 타당성 검증 포함) 심의 승인, 격리 상태 변경 및 최종 종결
 * - 로트/품목/입고 기준 미해결 NCR 차단 여부에 따른 출하 승인 적격성 검증
 * - 조치 과제(Action Item) 등록, 완료, 효과성 검증 및 삭제</p>
 *
 * <p>[트랜잭션/보안/성능 정책]
 * - 클래스 레벨 {@code @Transactional(readOnly = true)} 적용, 모든 상태 변경 메서드는 {@code @Transactional} 오버라이드
 * - 종결(CLOSED) 또는 무효(VOID) 상태의 NCR 및 하위 조치 과제에 대한 수정/삭제를 상태 가드로 차단
 * - {@code generateNcrNumber()}에 {@code synchronized}를 적용하여 동시성 채번 경합 방어</p>
 *
 * <p>[연관 컴포넌트]
 * - {@link NonConformanceReportRepository}, {@link NcrActionItemRepository}, {@link WmsInboundRepository}</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NonConformanceService {

    private final NonConformanceReportRepository ncrRepository;
    private final NcrActionItemRepository actionItemRepository;
    private final WmsInboundRepository wmsInboundRepository;

    private static final List<NcrStatus> BLOCKING_STATUSES = Arrays.asList(
            NcrStatus.SUBMITTED,
            NcrStatus.UNDER_INVESTIGATION,
            NcrStatus.DISPOSITION_PENDING,
            NcrStatus.REWORK_IN_PROGRESS
    );

    /**
     * 6대 핵심 반응형 NCR KPI(총 건수, 미해결, 격리 중, 재작업/특채, CAPA 연계, 종결률)를 집계한다.
     *
     * @return 집계된 {@link NcrKpiResponse}
     */
    public NcrKpiResponse getKpis() {
        long total = ncrRepository.count();
        long open = ncrRepository.countByStatusIn(Arrays.asList(
                NcrStatus.SUBMITTED,
                NcrStatus.UNDER_INVESTIGATION,
                NcrStatus.DISPOSITION_PENDING
        ));
        long quarantined = ncrRepository.countByQuarantineStatus(QuarantineStatus.QUARANTINED);
        long reworkConcession = ncrRepository.countByDispositionTypeIn(Arrays.asList(
                NcrDispositionType.REWORK,
                NcrDispositionType.CONCESSION
        ));
        long capaLinked = ncrRepository.countByCapaRequiredTrueOrCapaStatus(CapaLinkageStatus.LINKED);
        long closedCount = ncrRepository.countByStatusIn(List.of(NcrStatus.CLOSED));
        double closedRate = total > 0 ? Math.round(((double) closedCount / total * 100.0) * 10.0) / 10.0 : 0.0;

        return NcrKpiResponse.builder()
                .totalNcrCount(total)
                .openNcrCount(open)
                .quarantinedCount(quarantined)
                .reworkConcessionCount(reworkConcession)
                .capaLinkedCount(capaLinked)
                .closedRatePercent(closedRate)
                .build();
    }

    private LocalDate parseFlexibleDate(String raw, LocalDate fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String trimmed = raw.trim();
        if (trimmed.length() >= 10) trimmed = trimmed.substring(0, 10);
        try {
            return LocalDate.parse(trimmed);
        } catch (Exception e) {
            return fallback;
        }
    }

    private Page<NonConformanceReportResponse> queryNcrsSpec(
            String keyword, NcrOccurrenceStage stage, NcrSeverity severity,
            NcrStatus status, QuarantineStatus quarantineStatus,
            LocalDate startDate, LocalDate endDate, Pageable pageable) {
        Pageable effectivePageable = pageable.getSort().isSorted()
                ? pageable
                : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "id"));
        String cleanedKeyword = (keyword != null && !keyword.trim().isEmpty()) ? keyword.trim().toLowerCase() : null;

        Specification<NonConformanceReport> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (cleanedKeyword != null) {
                String pattern = "%" + cleanedKeyword + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("ncrNumber"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("title"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("productName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("itemCode"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("lotNumber"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("supplierName"), "")), pattern)
                ));
            }
            if (stage != null) predicates.add(cb.equal(root.get("stage"), stage));
            if (severity != null) predicates.add(cb.equal(root.get("severity"), severity));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (quarantineStatus != null) predicates.add(cb.equal(root.get("quarantineStatus"), quarantineStatus));
            if (startDate != null && endDate != null) {
                LocalDateTime startDt = startDate.atStartOfDay();
                LocalDateTime endDt = endDate.atTime(23, 59, 59, 999999999);
                predicates.add(cb.or(
                        cb.and(cb.isNotNull(root.get("occurredDate")), cb.between(root.get("occurredDate"), startDate, endDate)),
                        cb.and(cb.isNull(root.get("occurredDate")), cb.between(root.get("createdAt"), startDt, endDt))
                ));
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
        return ncrRepository.findAll(spec, effectivePageable).map(NonConformanceReportResponse::from);
    }

    /**
     * 다차원 조건(키워드, 발생 단계, 심각도, 상태, 격리 상태)으로 NCR 목록을 페이징 검색한다.
     *
     * @param keyword          검색 키워드
     * @param stage            발생 단계
     * @param severity         심각도
     * @param status           진행 상태
     * @param quarantineStatus 격리 상태
     * @param pageable         페이징 및 정렬 정보
     * @return 페이징된 {@link NonConformanceReportResponse} 목록
     */
    public Page<NonConformanceReportResponse> searchNcrs(
            String keyword,
            NcrOccurrenceStage stage,
            NcrSeverity severity,
            NcrStatus status,
            QuarantineStatus quarantineStatus,
            Pageable pageable
    ) {
        return ncrRepository.searchNcrs(keyword, stage, severity, status, quarantineStatus, pageable)
                .map(NonConformanceReportResponse::from);
    }

    /**
     * 기간 조건({@code startDate}, {@code endDate})을 포함하여 NCR 목록을 페이징 검색한다.
     *
     * @param keyword          검색 키워드
     * @param stage            발생 단계
     * @param severity         심각도
     * @param status           진행 상태
     * @param quarantineStatus 격리 상태
     * @param startDate        조회 시작일 문자열(yyyy-MM-dd)
     * @param endDate          조회 종료일 문자열(yyyy-MM-dd)
     * @param pageable         페이징 및 정렬 정보
     * @return 페이징된 {@link NonConformanceReportResponse} 목록
     */
    public Page<NonConformanceReportResponse> searchNcrs(
            String keyword,
            NcrOccurrenceStage stage,
            NcrSeverity severity,
            NcrStatus status,
            QuarantineStatus quarantineStatus,
            String startDate,
            String endDate,
            Pageable pageable
    ) {
        if ((startDate == null || startDate.isBlank()) && (endDate == null || endDate.isBlank())) {
            return searchNcrs(keyword, stage, severity, status, quarantineStatus, pageable);
        }
        LocalDate start = parseFlexibleDate(startDate, LocalDate.of(1900, 1, 1));
        LocalDate end = parseFlexibleDate(endDate, LocalDate.of(2999, 12, 31));
        return queryNcrsSpec(keyword, stage, severity, status, quarantineStatus, start, end, pageable);
    }

    /**
     * ID로 부적합 보고서(NCR) 단건을 조회한다.
     *
     * @param id NCR ID
     * @return 조회된 {@link NonConformanceReportResponse}
     * @throws IllegalArgumentException 보고서를 찾을 수 없는 경우
     */
    public NonConformanceReportResponse getNcrById(Long id) {
        NonConformanceReport ncr = ncrRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("부적합 보고서를 찾을 수 없습니다. (ID: " + id + ")"));
        return NonConformanceReportResponse.from(ncr);
    }

    /**
     * NCR 번호로 부적합 보고서 단건을 조회한다.
     *
     * @param ncrNumber NCR 번호
     * @return 조회된 {@link NonConformanceReportResponse}
     * @throws IllegalArgumentException 보고서를 찾을 수 없는 경우
     */
    public NonConformanceReportResponse getNcrByNumber(String ncrNumber) {
        NonConformanceReport ncr = ncrRepository.findByNcrNumber(ncrNumber)
                .orElseThrow(() -> new IllegalArgumentException("부적합 보고서를 찾을 수 없습니다. (NCR 번호: " + ncrNumber + ")"));
        return NonConformanceReportResponse.from(ncr);
    }

    /**
     * 신규 부적합 보고서(NCR)를 등록한다. CRITICAL 심각도인 경우 CAPA 연계를 필수 상태로 자동 지정한다.
     *
     * @param req      NCR 생성 요청 DTO
     * @param username 등록자 계정명
     * @return 생성된 {@link NonConformanceReportResponse}
     * @throws IllegalArgumentException 요청된 NCR 번호가 이미 존재하는 경우
     */
    @Transactional
    public NonConformanceReportResponse createNcr(NcrCreateRequest req, String username) {
        String ncrNumber = req.getNcrNumber();
        if (ncrNumber == null || ncrNumber.isBlank()) {
            ncrNumber = generateNcrNumber();
        } else if (ncrRepository.findByNcrNumber(ncrNumber).isPresent()) {
            throw new IllegalArgumentException("이미 존재하는 NCR 번호입니다: " + ncrNumber);
        }

        QuarantineStatus quarantine = req.getQuarantineStatus() != null
                ? req.getQuarantineStatus()
                : QuarantineStatus.QUARANTINED;

        boolean isCritical = req.getSeverity() == NcrSeverity.CRITICAL;
        boolean capaReq = Boolean.TRUE.equals(req.getCapaRequired()) || isCritical;
        CapaLinkageStatus capaStatus = capaReq ? CapaLinkageStatus.REQUIRED : CapaLinkageStatus.NOT_REQUIRED;

        NonConformanceReport ncr = NonConformanceReport.builder()
                .ncrNumber(ncrNumber)
                .title(req.getTitle())
                .stage(req.getStage() != null ? req.getStage() : NcrOccurrenceStage.INCOMING_INSPECTION)
                .severity(req.getSeverity() != null ? req.getSeverity() : NcrSeverity.MAJOR)
                .status(NcrStatus.SUBMITTED)
                .sourceType(req.getSourceType() != null ? req.getSourceType() : "WMS_INBOUND")
                .sourceRecordId(req.getSourceRecordId())
                .itemCode(req.getItemCode())
                .productName(req.getProductName())
                .lotNumber(req.getLotNumber())
                .affectedQuantity(req.getAffectedQuantity() != null ? req.getAffectedQuantity() : BigDecimal.ZERO)
                .unit(req.getUnit() != null ? req.getUnit() : "EA")
                .supplierName(req.getSupplierName())
                .occurredDate(req.getOccurredDate() != null ? req.getOccurredDate() : LocalDate.now())
                .discoveredBy(req.getDiscoveredBy() != null ? req.getDiscoveredBy() : username)
                .defectType(req.getDefectType())
                .defectDescription(req.getDefectDescription())
                .immediateAction(req.getImmediateAction())
                .quarantineStatus(quarantine)
                .quarantineLocation(req.getQuarantineLocation())
                .dispositionType(NcrDispositionType.PENDING)
                .capaRequired(capaReq)
                .capaStatus(capaStatus)
                .capaRationale(req.getCapaRationale())
                .createdBy(username)
                .updatedBy(username)
                .build();

        NonConformanceReport saved = ncrRepository.save(ncr);
        log.info("[NCR] 신규 부적합 보고서 생성 완료: 번호 {}, 품목 {}, 작성자 {}", saved.getNcrNumber(), saved.getItemCode(), username);
        return NonConformanceReportResponse.from(saved);
    }

    /**
     * 입고(WmsInbound) 불합격 건을 기반으로 격리 창고 지정이 포함된 NCR을 원클릭 생성한다.
     *
     * @param inboundId 입고 레코드 ID
     * @param username  등록자 계정명
     * @return 생성된 {@link NonConformanceReportResponse}
     * @throws IllegalArgumentException 입고 레코드를 찾을 수 없는 경우
     */
    @Transactional
    public NonConformanceReportResponse createFromInbound(Long inboundId, String username) {
        WmsInbound inbound = wmsInboundRepository.findById(inboundId)
                .orElseThrow(() -> new IllegalArgumentException("입고 레코드를 찾을 수 없습니다. (ID: " + inboundId + ")"));

        String title = String.format("[입고 검사 부적합] %s (LOT: %s)",
                inbound.getProductName(),
                inbound.getLotNumber() != null ? inbound.getLotNumber() : "미상");

        String defectDesc = String.format("입고 검사 불합격 (상태: %s, 검사결과: %s, 완제품결과: %s, 비고: %s)",
                inbound.getInboundInspectionStatus() != null ? inbound.getInboundInspectionStatus() : "미정",
                inbound.getInboundInspectionResult() != null ? inbound.getInboundInspectionResult() : "판정 중",
                inbound.getFinalInspectionResult() != null ? inbound.getFinalInspectionResult() : "판정 중",
                inbound.getRemark() != null ? inbound.getRemark() : "없음");

        NcrCreateRequest req = NcrCreateRequest.builder()
                .title(title)
                .stage(NcrOccurrenceStage.INCOMING_INSPECTION)
                .severity(NcrSeverity.MAJOR)
                .sourceType("WMS_INBOUND")
                .sourceRecordId(inbound.getId())
                .itemCode(inbound.getItemCode())
                .productName(inbound.getProductName())
                .lotNumber(inbound.getLotNumber())
                .affectedQuantity(inbound.getQuantity() != null ? BigDecimal.valueOf(inbound.getQuantity()) : BigDecimal.ZERO)
                .unit("EA")
                .supplierName(inbound.getManufacturer())
                .occurredDate(LocalDate.now())
                .discoveredBy(username)
                .defectType("입고 검사 기준 이탈")
                .defectDescription(defectDesc)
                .immediateAction("입고 보류(HOLD) 등록 및 격리창고 Q-101 입고 표기")
                .quarantineStatus(QuarantineStatus.QUARANTINED)
                .quarantineLocation("원자재 격리창고 Q-101")
                .capaRequired(false)
                .build();

        return createNcr(req, username);
    }

    /**
     * NCR 기본 정보를 수정한다. 종결 또는 무효화된 NCR은 수정할 수 없다.
     *
     * @param id       NCR ID
     * @param req      수정 요청 DTO
     * @param username 수정자 계정명
     * @return 수정된 {@link NonConformanceReportResponse}
     * @throws IllegalArgumentException 보고서를 찾을 수 없는 경우
     * @throws IllegalStateException    종결 또는 무효화된 NCR인 경우
     */
    @Transactional
    public NonConformanceReportResponse updateNcr(Long id, NcrUpdateRequest req, String username) {
        NonConformanceReport ncr = ncrRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("부적합 보고서를 찾을 수 없습니다. (ID: " + id + ")"));

        if (ncr.getStatus() == NcrStatus.CLOSED || ncr.getStatus() == NcrStatus.VOID) {
            throw new IllegalStateException("종결 또는 무효화된 NCR은 수정할 수 없습니다.");
        }

        if (req.getTitle() != null && !req.getTitle().isBlank()) ncr.setTitle(req.getTitle());
        if (req.getStage() != null) ncr.setStage(req.getStage());
        if (req.getSeverity() != null) ncr.setSeverity(req.getSeverity());
        if (req.getItemCode() != null && !req.getItemCode().isBlank()) ncr.setItemCode(req.getItemCode());
        if (req.getProductName() != null && !req.getProductName().isBlank()) ncr.setProductName(req.getProductName());
        if (req.getLotNumber() != null) ncr.setLotNumber(req.getLotNumber());
        if (req.getAffectedQuantity() != null) ncr.setAffectedQuantity(req.getAffectedQuantity());
        if (req.getUnit() != null) ncr.setUnit(req.getUnit());
        if (req.getSupplierName() != null) ncr.setSupplierName(req.getSupplierName());
        if (req.getOccurredDate() != null) ncr.setOccurredDate(req.getOccurredDate());
        if (req.getDiscoveredBy() != null) ncr.setDiscoveredBy(req.getDiscoveredBy());
        if (req.getDefectType() != null) ncr.setDefectType(req.getDefectType());
        if (req.getDefectDescription() != null && !req.getDefectDescription().isBlank()) ncr.setDefectDescription(req.getDefectDescription());
        if (req.getImmediateAction() != null) ncr.setImmediateAction(req.getImmediateAction());
        if (req.getQuarantineStatus() != null) ncr.setQuarantineStatus(req.getQuarantineStatus());
        if (req.getQuarantineLocation() != null) ncr.setQuarantineLocation(req.getQuarantineLocation());
        if (req.getRootCauseAnalysis() != null) ncr.setRootCauseAnalysis(req.getRootCauseAnalysis());
        if (req.getCapaRequired() != null) {
            ncr.setCapaRequired(req.getCapaRequired());
            if (Boolean.TRUE.equals(req.getCapaRequired()) && ncr.getCapaStatus() == CapaLinkageStatus.NOT_REQUIRED) {
                ncr.setCapaStatus(CapaLinkageStatus.REQUIRED);
            }
        }
        if (req.getCapaRationale() != null) ncr.setCapaRationale(req.getCapaRationale());

        ncr.setUpdatedBy(username);
        return NonConformanceReportResponse.from(ncr);
    }

    /**
     * 근본 원인 조사 내용(5-Why / 어골도 분석)을 제출하고 상태를 처리 대기({@code DISPOSITION_PENDING})로 전이한다.
     *
     * @param id       NCR ID
     * @param req      원인 조사 요청 DTO
     * @param username 제출자 계정명
     * @return 갱신된 {@link NonConformanceReportResponse}
     * @throws IllegalArgumentException 보고서를 찾을 수 없는 경우
     * @throws IllegalStateException    종결 또는 무효화된 NCR인 경우
     */
    @Transactional
    public NonConformanceReportResponse submitInvestigation(Long id, NcrInvestigationRequest req, String username) {
        NonConformanceReport ncr = ncrRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("부적합 보고서를 찾을 수 없습니다. (ID: " + id + ")"));

        if (ncr.getStatus() == NcrStatus.CLOSED || ncr.getStatus() == NcrStatus.VOID) {
            throw new IllegalStateException("종결되었거나 무효화된 부적합 보고서는 원인 조사를 수정할 수 없습니다.");
        }

        ncr.setRootCauseAnalysis(req.getRootCauseAnalysis());
        if (req.getCapaRequired() != null) {
            ncr.setCapaRequired(req.getCapaRequired());
            ncr.setCapaStatus(Boolean.TRUE.equals(req.getCapaRequired()) ? CapaLinkageStatus.REQUIRED : CapaLinkageStatus.NOT_REQUIRED);
        }
        if (req.getCapaRationale() != null) {
            ncr.setCapaRationale(req.getCapaRationale());
        }

        if (ncr.getStatus() == NcrStatus.SUBMITTED) {
            ncr.setStatus(NcrStatus.DISPOSITION_PENDING);
        }
        ncr.setUpdatedBy(username);

        log.info("[NCR] 원인 조사 제출 완료: 번호 {}, 담당자 {}", ncr.getNcrNumber(), username);
        return NonConformanceReportResponse.from(ncr);
    }

    /**
     * 처리(Disposition) 방안을 심의 및 승인한다.
     * 특채(CONCESSION) 시 타당성 사유, 재작업(REWORK) 시 작업지침 및 재검사 기준을 필수 검증한다.
     *
     * @param id       NCR ID
     * @param req      처리 방안 요청 DTO
     * @param username 승인자 계정명
     * @return 갱신된 {@link NonConformanceReportResponse}
     * @throws IllegalArgumentException 보고서를 찾을 수 없는 경우
     * @throws IllegalStateException    종결/무효 상태이거나 특채/재작업 필수 요건이 누락된 경우
     */
    @Transactional
    public NonConformanceReportResponse decideDisposition(Long id, NcrDispositionRequest req, String username) {
        NonConformanceReport ncr = ncrRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("부적합 보고서를 찾을 수 없습니다. (ID: " + id + ")"));

        if (ncr.getStatus() == NcrStatus.CLOSED || ncr.getStatus() == NcrStatus.VOID) {
            throw new IllegalStateException("종결되었거나 무효화된 부적합 보고서는 처리 방안을 변경할 수 없습니다.");
        }

        if (req.getDispositionType() == NcrDispositionType.CONCESSION) {
            if (req.getConcessionJustification() == null || req.getConcessionJustification().trim().isEmpty()) {
                throw new IllegalStateException("특채(Concession/양보) 승인 시 품질 및 안전성에 미치는 영향이 없음을 증명하는 타당성 사유가 필수입니다. (ISO 13485:2016 §8.3)");
            }
        }

        if (req.getDispositionType() == NcrDispositionType.REWORK) {
            if (req.getReworkInstructions() == null || req.getReworkInstructions().trim().isEmpty()) {
                throw new IllegalStateException("재작업(Rework) 판정 시 재작업 작업지침 및 재검사 기준이 필수입니다. (21 CFR 820.90)");
            }
        }

        ncr.setDispositionType(req.getDispositionType());
        ncr.setDispositionDetails(req.getDispositionDetails());
        ncr.setDispositionApprovedBy(username);
        ncr.setDispositionApprovedAt(LocalDateTime.now());
        ncr.setReworkInstructions(req.getReworkInstructions());
        ncr.setConcessionJustification(req.getConcessionJustification());

        if (req.getDispositionType() == NcrDispositionType.REWORK) {
            ncr.setStatus(NcrStatus.REWORK_IN_PROGRESS);
        } else {
            ncr.setStatus(NcrStatus.DISPOSITION_APPROVED);
        }

        if (req.getCapaRequired() != null) {
            ncr.setCapaRequired(req.getCapaRequired());
            if (Boolean.TRUE.equals(req.getCapaRequired())) {
                ncr.setCapaStatus(req.getCapaReferenceId() != null && !req.getCapaReferenceId().isBlank()
                        ? CapaLinkageStatus.LINKED
                        : CapaLinkageStatus.REQUIRED);
            } else {
                ncr.setCapaStatus(CapaLinkageStatus.NOT_REQUIRED);
            }
        }

        if (req.getCapaReferenceId() != null && !req.getCapaReferenceId().isBlank()) {
            ncr.setCapaReferenceId(req.getCapaReferenceId());
            ncr.setCapaStatus(CapaLinkageStatus.LINKED);
        }
        if (req.getCapaRationale() != null) {
            ncr.setCapaRationale(req.getCapaRationale());
        }

        ncr.setUpdatedBy(username);
        log.info("[NCR] 처리방안 승인 완료: 번호 {}, 방안 {}, 승인자 {}", ncr.getNcrNumber(), ncr.getDispositionType(), username);
        return NonConformanceReportResponse.from(ncr);
    }

    /**
     * 부적합품의 격리 상태 및 격리 보관 위치를 변경한다.
     *
     * @param id       NCR ID
     * @param req      격리 상태 변경 요청 DTO
     * @param username 수정자 계정명
     * @return 갱신된 {@link NonConformanceReportResponse}
     * @throws IllegalArgumentException 보고서를 찾을 수 없는 경우
     */
    @Transactional
    public NonConformanceReportResponse updateQuarantine(Long id, NcrQuarantineUpdateRequest req, String username) {
        NonConformanceReport ncr = ncrRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("부적합 보고서를 찾을 수 없습니다. (ID: " + id + ")"));

        ncr.setQuarantineStatus(req.getQuarantineStatus());
        if (req.getQuarantineLocation() != null) {
            ncr.setQuarantineLocation(req.getQuarantineLocation());
        }
        ncr.setUpdatedBy(username);
        return NonConformanceReportResponse.from(ncr);
    }

    /**
     * 처리 방안 결정 및 모든 조치 과제 완료 여부를 검증한 후 NCR을 최종 종결(CLOSED)한다.
     *
     * @param id       NCR ID
     * @param req      종결 요청 DTO
     * @param username 종결자 계정명
     * @return 종결된 {@link NonConformanceReportResponse}
     * @throws IllegalArgumentException 보고서를 찾을 수 없는 경우
     * @throws IllegalStateException    처리 방안 미결정 또는 미완료 조치 과제가 남아있는 경우
     */
    @Transactional
    public NonConformanceReportResponse closeNcr(Long id, NcrCloseRequest req, String username) {
        NonConformanceReport ncr = ncrRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("부적합 보고서를 찾을 수 없습니다. (ID: " + id + ")"));

        if (ncr.getDispositionType() == NcrDispositionType.PENDING) {
            throw new IllegalStateException("처리 방안(Disposition)이 결정되지 않은 NCR은 종결할 수 없습니다.");
        }

        // 미완료된 조치 과제가 있는지 확인
        if (ncr.getActionItems() != null) {
            boolean hasPendingActions = ncr.getActionItems().stream()
                    .anyMatch(a -> a.getStatus() == NcrActionStatus.PENDING || a.getStatus() == NcrActionStatus.IN_PROGRESS);
            if (hasPendingActions) {
                throw new IllegalStateException("진행 중이거나 대기 중인 조치 과제가 남아 있어 종결할 수 없습니다. 모든 과제를 완료 후 종결하십시오.");
            }
        }

        ncr.setStatus(NcrStatus.CLOSED);
        ncr.setClosedBy(username);
        ncr.setClosedAt(LocalDateTime.now());
        ncr.setClosureRemarks(req.getClosureRemarks());
        if (ncr.getQuarantineStatus() == QuarantineStatus.QUARANTINED) {
            ncr.setQuarantineStatus(QuarantineStatus.RELEASED_FROM_QUARANTINE);
        }
        ncr.setUpdatedBy(username);

        log.info("[NCR] 부적합 보고서 최종 종결: 번호 {}, 종결자 {}", ncr.getNcrNumber(), username);
        return NonConformanceReportResponse.from(ncr);
    }

    /**
     * 로트 번호 및 입고 ID 기준으로 미해결 NCR 및 품질검사 불합격 여부를 확인하여 출하 승인 적격성을 검증한다.
     *
     * @param lotNumber 로트 번호
     * @param itemCode  품목코드
     * @param inboundId 입고 레코드 ID
     * @return 출하 가능 여부 및 차단 사유가 담긴 {@link ReleaseEligibilityResponse}
     */
    public ReleaseEligibilityResponse checkReleaseEligibility(String lotNumber, String itemCode, Long inboundId) {
        List<NonConformanceReport> blockingList = new ArrayList<>();

        if (lotNumber != null && !lotNumber.isBlank()) {
            blockingList.addAll(ncrRepository.findByLotNumberAndStatusIn(lotNumber, BLOCKING_STATUSES));
        }

        if (inboundId != null) {
            blockingList.addAll(ncrRepository.findBySourceRecordIdAndStatusIn(inboundId, BLOCKING_STATUSES));
        }

        // 중복 제거
        List<NonConformanceReport> distinctBlocking = blockingList.stream()
                .distinct()
                .collect(Collectors.toList());

        String inspectionResult = "적합";
        if (inboundId != null) {
            var inboundOpt = wmsInboundRepository.findById(inboundId);
            if (inboundOpt.isPresent()) {
                var inbound = inboundOpt.get();
                if ("부적합".equalsIgnoreCase(inbound.getFinalInspectionResult())
                        || "부적합".equalsIgnoreCase(inbound.getInboundInspectionResult())) {
                    inspectionResult = "부적합";
                }
            }
        }

        if (!distinctBlocking.isEmpty()) {
            List<NonConformanceReportResponse> dtos = distinctBlocking.stream()
                    .map(NonConformanceReportResponse::from)
                    .collect(Collectors.toList());
            return ReleaseEligibilityResponse.builder()
                    .eligible(false)
                    .lotNumber(lotNumber)
                    .itemCode(itemCode)
                    .inboundId(inboundId)
                    .inspectionResult(inspectionResult)
                    .releaseStatus("RELEASE_BLOCKED_NCR")
                    .blockingNcrCount(distinctBlocking.size())
                    .blockingNcrs(dtos)
                    .message("미해결 부적합 보고서(" + distinctBlocking.size() + "건)가 존재하여 출하가 차단(HOLD)되었습니다.")
                    .build();
        }

        if ("부적합".equalsIgnoreCase(inspectionResult)) {
            return ReleaseEligibilityResponse.builder()
                    .eligible(false)
                    .lotNumber(lotNumber)
                    .itemCode(itemCode)
                    .inboundId(inboundId)
                    .inspectionResult(inspectionResult)
                    .releaseStatus("RELEASE_BLOCKED_INSPECTION")
                    .blockingNcrCount(0)
                    .message("품질 검사 결과가 부적합으로 판정되어 출하할 수 없습니다.")
                    .build();
        }

        return ReleaseEligibilityResponse.builder()
                .eligible(true)
                .lotNumber(lotNumber)
                .itemCode(itemCode)
                .inboundId(inboundId)
                .inspectionResult(inspectionResult)
                .releaseStatus("RELEASE_PERMITTED")
                .blockingNcrCount(0)
                .message("모든 품질 검사 및 부적합 통제를 통과하여 정상 출하 승인이 가능합니다.")
                .build();
    }

    // ─────────────────────────────────────────────────────────────
    // 조치 과제(Action Items) 서브 엔티티 관리
    // ─────────────────────────────────────────────────────────────

    /**
     * 특정 NCR에 하위 조치 과제(Action Item)를 추가한다.
     *
     * @param ncrId    NCR ID
     * @param req      조치 과제 생성 요청 DTO
     * @param username 작성자 계정명
     * @return 생성된 {@link NcrActionItemResponse}
     * @throws IllegalArgumentException NCR을 찾을 수 없는 경우
     * @throws IllegalStateException    종결 또는 무효화된 NCR인 경우
     */
    @Transactional
    public NcrActionItemResponse addActionItem(Long ncrId, NcrActionItemRequest req, String username) {
        NonConformanceReport ncr = ncrRepository.findById(ncrId)
                .orElseThrow(() -> new IllegalArgumentException("부적합 보고서를 찾을 수 없습니다. (ID: " + ncrId + ")"));

        if (ncr.getStatus() == NcrStatus.CLOSED || ncr.getStatus() == NcrStatus.VOID) {
            throw new IllegalStateException("종결되었거나 무효화된 부적합 보고서에는 조치 과제를 추가할 수 없습니다.");
        }

        int order = req.getItemOrder() != null ? req.getItemOrder() : (ncr.getActionItems().size() + 1);

        NcrActionItem item = NcrActionItem.builder()
                .ncrReport(ncr)
                .itemOrder(order)
                .actionType(req.getActionType() != null ? req.getActionType() : NcrActionType.CORRECTION)
                .description(req.getDescription())
                .assignee(req.getAssignee())
                .dueDate(req.getDueDate())
                .status(NcrActionStatus.PENDING)
                .verificationResult(VerificationResult.PENDING)
                .createdBy(username)
                .updatedBy(username)
                .build();

        ncr.addActionItem(item);
        NcrActionItem saved = actionItemRepository.save(item);
        return NcrActionItemResponse.from(saved);
    }

    /**
     * 조치 과제를 완료(COMPLETED) 상태로 처리한다.
     *
     * @param actionId 조치 과제 ID
     * @param username 처리자 계정명
     * @return 갱신된 {@link NcrActionItemResponse}
     * @throws IllegalArgumentException 조치 과제를 찾을 수 없는 경우
     * @throws IllegalStateException    상위 NCR이 종결 또는 무효 상태인 경우
     */
    @Transactional
    public NcrActionItemResponse completeActionItem(Long actionId, String username) {
        NcrActionItem item = actionItemRepository.findById(actionId)
                .orElseThrow(() -> new IllegalArgumentException("조치 과제를 찾을 수 없습니다. (ID: " + actionId + ")"));

        if (item.getNcrReport() != null && (item.getNcrReport().getStatus() == NcrStatus.CLOSED || item.getNcrReport().getStatus() == NcrStatus.VOID)) {
            throw new IllegalStateException("종결되었거나 무효화된 부적합 보고서의 조치 과제는 완료 처리할 수 없습니다.");
        }

        item.setStatus(NcrActionStatus.COMPLETED);
        item.setCompletedAt(LocalDateTime.now());
        item.setUpdatedBy(username);
        return NcrActionItemResponse.from(item);
    }

    /**
     * 완료된 조치 과제에 대한 효과성 검증 결과를 기록한다.
     *
     * @param actionId 조치 과제 ID
     * @param result   검증 결과({@link VerificationResult})
     * @param notes    검증 비고
     * @param username 검증자 계정명
     * @return 갱신된 {@link NcrActionItemResponse}
     * @throws IllegalArgumentException 조치 과제를 찾을 수 없는 경우
     * @throws IllegalStateException    상위 NCR이 종결 또는 무효 상태인 경우
     */
    @Transactional
    public NcrActionItemResponse verifyActionItem(Long actionId, VerificationResult result, String notes, String username) {
        NcrActionItem item = actionItemRepository.findById(actionId)
                .orElseThrow(() -> new IllegalArgumentException("조치 과제를 찾을 수 없습니다. (ID: " + actionId + ")"));

        if (item.getNcrReport() != null && (item.getNcrReport().getStatus() == NcrStatus.CLOSED || item.getNcrReport().getStatus() == NcrStatus.VOID)) {
            throw new IllegalStateException("종결되었거나 무효화된 부적합 보고서의 조치 과제는 검증할 수 없습니다.");
        }

        item.setVerificationResult(result);
        item.setVerifiedBy(username);
        item.setVerifiedAt(LocalDateTime.now());
        item.setVerificationNotes(notes);
        item.setUpdatedBy(username);
        return NcrActionItemResponse.from(item);
    }

    /**
     * 조치 과제를 삭제한다.
     *
     * @param actionId 조치 과제 ID
     * @param username 삭제자 계정명
     * @throws IllegalArgumentException 조치 과제를 찾을 수 없는 경우
     * @throws IllegalStateException    상위 NCR이 종결 또는 무효 상태인 경우
     */
    @Transactional
    public void deleteActionItem(Long actionId, String username) {
        NcrActionItem item = actionItemRepository.findById(actionId)
                .orElseThrow(() -> new IllegalArgumentException("조치 과제를 찾을 수 없습니다. (ID: " + actionId + ")"));

        if (item.getNcrReport() != null && (item.getNcrReport().getStatus() == NcrStatus.CLOSED || item.getNcrReport().getStatus() == NcrStatus.VOID)) {
            throw new IllegalStateException("종결되었거나 무효화된 부적합 보고서의 조치 과제는 삭제할 수 없습니다.");
        }

        actionItemRepository.delete(item);
    }

    /**
     * 월별 NCR 자동 채번({@code NCR-YYYYMM-NNN})을 생성한다. 동시성 경합 방어를 위해 동기화된다.
     *
     * @return 신규 채번된 NCR 번호
     */
    private synchronized String generateNcrNumber() {
        String yearMonth = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        String prefix = "NCR-" + yearMonth + "-";

        return ncrRepository.findTopByNcrNumberStartingWithOrderByNcrNumberDesc(prefix)
                .map(last -> {
                    try {
                        String suffix = last.getNcrNumber().substring(prefix.length());
                        int nextNum = Integer.parseInt(suffix) + 1;
                        return String.format("%s%03d", prefix, nextNum);
                    } catch (Exception e) {
                        return prefix + "001";
                    }
                })
                .orElse(prefix + "001");
    }
}
