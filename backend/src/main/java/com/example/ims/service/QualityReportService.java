package com.example.ims.service;

import com.example.ims.entity.QualityReport;
import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;
import com.example.ims.entity.WmsInboundHistory;
import com.example.ims.repository.QualityReportRepository;
import com.example.ims.repository.WmsInboundHistoryRepository;
import com.example.ims.repository.WmsInboundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import com.example.ims.repository.UserRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 입고 품질 검사(Quality Report) 및 시험성적서(COA) 요청·검수 등급 산출 서비스
 *
 * <p><b>[기능 정의]</b><br>
 * WMS 입고 건에 대한 품질 검사 결과 입력/배치 수정, 출하 승인 기록 조회, COA 미등록 제조사 일괄/리마인드 메일 발송,
 * 검수 등급({@code TIGHTENED}/{@code NORMAL}/{@code REDUCED}) 동적 산출 및 부적합 통계를 처리합니다.
 *
 * <p><b>[주요 역할]</b>
 * <ul>
 *   <li>입고 품질 검사 단건/배치 업데이트({@link #updateInbound}, {@link #updateInboundBatch}) 및 최종 완료 잠금</li>
 *   <li>COA 미등록 입고 건 대상 제조사별 요청 메일 발송({@link #sendCoaRequestEmails}) 및 리마인드 발송({@link #sendCoaReminderEmails})</li>
 *   <li>입고 목록/엑셀 내보내기({@link #exportInbound}) 및 엑셀 대량 업로드({@link #importInboundExcel})</li>
 *   <li>최근 이력 기반 품목별 검수 난이도 차등화({@link #enrichInboundInspectionLevels}) 및 부적합 KPI 집계({@link #getNonConformingStats})</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 *   <li>{@link ThreadLocal} 버퍼({@code INBOUND_HISTORY_BATCH})를 통해 변경 이력을 단일 배치로 저장합니다.</li>
 *   <li>{@code batchInsertCoaRequestLogs}는 {@code GenerationType.IDENTITY} 제약을 우회하기 위해 {@link org.springframework.jdbc.core.JdbcTemplate#batchUpdate} (청크 150건)로 일괄 INSERT합니다.</li>
 *   <li>엑셀 내보내기 시 기본 기간(3개월) 및 최대 5,000건 제한으로 OOM을 방어합니다.</li>
 *   <li>제조사 계정은 타 제조사 입고 정보 수정 및 이력 열람이 차단됩니다.</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link QualityReportRepository}, {@link WmsInboundRepository}, {@link WmsInboundHistoryRepository},
 * {@link WmsService}, {@link EmailService}, {@link CoaRequestLogRepository}, {@link SystemSettingRepository}
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QualityReportService {

    private final RecipientGuard recipientGuard;
    private final QualityReportRepository qualityReportRepository;
    private final WmsInboundRepository inboundRepository;
    private final WmsInboundHistoryRepository historyRepository;
    private final AuditLogService auditLogService;
    private final WmsService wmsService;
    private final ExcelExportService excelExportService;
    private final UserRepository userRepository;
    private final PermissionService permissionService;
    private final com.example.ims.repository.ProductRepository productRepository;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final com.example.ims.repository.ManufacturerRepository manufacturerRepository;
    private final com.example.ims.service.EmailService emailService;
    private final com.example.ims.repository.CoaRequestLogRepository coaRequestLogRepository;
    private final com.example.ims.repository.SystemSettingRepository systemSettingRepository;
    private final FileStorageService fileStorageService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @org.springframework.beans.factory.annotation.Value("${app.quality.export.default-months:3}")
    private int exportDefaultMonths = 3;

    @org.springframework.beans.factory.annotation.Value("${app.quality.export.max-limit:5000}")
    private int exportMaxLimit = 5000;

    @org.springframework.beans.factory.annotation.Value("${app.quality.inspection.lookback-days:180}")
    private int inspectionLookbackDays = 180;

    @org.springframework.beans.factory.annotation.Value("${app.quality.inspection.tightened-defect-count:1}")
    private int tightenedDefectCount = 1;

    @org.springframework.beans.factory.annotation.Value("${app.quality.inspection.tightened-consecutive-pass:3}")
    private int tightenedConsecutivePass = 3;

    @org.springframework.beans.factory.annotation.Value("${app.quality.inspection.reduced-consecutive-pass:5}")
    private int reducedConsecutivePass = 5;

    /**
     * 품질 리포트를 제출하고 연관된 입고 건을 최종 검사 완료 상태로 전환합니다.
     *
     * @param report 제출할 품질 리포트 엔티티
     * @return 저장된 품질 리포트 엔티티
     */
    @Transactional
    public QualityReport submitReport(QualityReport report) {
        // 이 메서드는 기존 호환성을 위해 유지하거나, 필요 시 제거/수정합니다.
        QualityReport savedReport = qualityReportRepository.save(report);
        WmsInbound inbound = inboundRepository.findById(report.getWmsInboundId())
                .orElseThrow(() -> new RuntimeException("Inbound entry not found"));
        
        // 최종 검사 완료로 간주
        inbound.setOverallStatus(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE);
        inboundRepository.save(inbound);

        return savedReport;
    }

    /**
     * 적부판정일(또는 입고/검수일자) 기준 출하 승인 기록 조회
     */
    @Transactional(readOnly = true)
    public List<WmsInbound> getReleaseRecords(String date) {
        return getReleaseRecords(date, null);
    }

    /**
     * 시작/종료 일자 및 제조사 필터 조건으로 출하 승인 기록을 조회합니다.
     *
     * @param date          단일 기준일자(기간 미지정 시 폴백)
     * @param startDate     조회 시작일(yyyy-MM-dd)
     * @param endDate       조회 종료일(yyyy-MM-dd)
     * @param companyFilter 제조사 필터명 (선택)
     * @return 입고 엔티티 목록
     */
    @Transactional(readOnly = true)
    public List<WmsInbound> getReleaseRecords(String date, String startDate, String endDate, String companyFilter) {
        if ((startDate == null || startDate.isBlank()) && (endDate == null || endDate.isBlank())) {
            return getReleaseRecords(date, companyFilter);
        }
        java.time.LocalDate today = java.time.LocalDate.now();
        java.time.LocalDate startLocal = today.minusMonths(3);
        java.time.LocalDate endLocal = today;
        try {
            if (startDate != null && !startDate.isBlank()) {
                startLocal = java.time.LocalDate.parse(startDate.trim());
            }
            if (endDate != null && !endDate.isBlank()) {
                endLocal = java.time.LocalDate.parse(endDate.trim());
            }
        } catch (Exception ignored) {
        }
        java.time.ZoneId kst = java.time.ZoneId.of("Asia/Seoul");
        java.time.LocalDateTime start = startLocal.atStartOfDay(kst).toOffsetDateTime().toLocalDateTime();
        java.time.LocalDateTime end = endLocal.atTime(23, 59, 59, 999999999).atZone(kst).toOffsetDateTime().toLocalDateTime();
        List<WmsInbound> list = new java.util.ArrayList<>(inboundRepository.findByInboundDateBetween(start, end));
        if (companyFilter != null && !companyFilter.trim().isEmpty()) {
            list = list.stream()
                    .filter(item -> companyFilter.equals(item.getManufacturer()))
                    .collect(java.util.stream.Collectors.toList());
        }
        return list;
    }

    /**
     * 특정 일자(입고일 또는 품질판정일) 기준 출하 승인 기록을 조회합니다.
     *
     * @param date          기준 일자(yyyy-MM-dd)
     * @param companyFilter 제조사 필터명 (선택)
     * @return 입고 엔티티 목록
     */
    @Transactional(readOnly = true)
    public List<WmsInbound> getReleaseRecords(String date, String companyFilter) {
        String targetDateStr = (date != null && !date.trim().isEmpty()) ? date.trim() : java.time.LocalDate.now().toString();
        java.time.LocalDate targetDate;
        try {
            targetDate = java.time.LocalDate.parse(targetDateStr);
        } catch (Exception e) {
            targetDate = java.time.LocalDate.now();
        }

        java.time.ZoneId kst = java.time.ZoneId.of("Asia/Seoul");
        java.time.LocalDateTime start = targetDate.atStartOfDay(kst).toOffsetDateTime().toLocalDateTime();
        java.time.LocalDateTime end = targetDate.atTime(23, 59, 59, 999999999).atZone(kst).toOffsetDateTime().toLocalDateTime();

        // 1. inboundDate 일시 범위로 검색
        List<WmsInbound> listByInboundDate = new java.util.ArrayList<>(inboundRepository.findByInboundDateBetween(start, end));
        
        // 2. coaDecisionDate 일치 내역도 추가 수집
        List<WmsInbound> listByDecisionDate = inboundRepository.findByQualityDecisionDate(targetDateStr);
        java.util.Set<Long> existingIds = listByInboundDate.stream().map(WmsInbound::getId).collect(java.util.stream.Collectors.toSet());

        for (WmsInbound item : listByDecisionDate) {
            if (!existingIds.contains(item.getId())) {
                listByInboundDate.add(item);
                existingIds.add(item.getId());
            }
        }

        // 3. [보안 강화] 제조사 소속 유저인 경우 소속 회사 데이터만 필터링
        if (companyFilter != null && !companyFilter.trim().isEmpty()) {
            listByInboundDate = listByInboundDate.stream()
                    .filter(item -> companyFilter.equals(item.getManufacturer()))
                    .collect(java.util.stream.Collectors.toList());
        }

        return listByInboundDate;
    }

    /**
     * Update an inbound quality report from the grid UI.
     * Restricts editing if the status is already 'Final Complete'.
     * Logs the changes to WmsInboundHistory.
     * 
     * 입고 품질 검사 내역을 그리드 또는 상세 뷰에서 수정합니다.
     * '최종 검사 완료' 상태인 경우 서버단에서 수정을 차단(방어)합니다.
     * 필드를 업데이트한 후, 상태 자동 변환 로직(updateOverallStatus)을 호출하며, 전체 변경 내역을 이력(History) 테이블에 기록합니다.
     * 
     * @param id The ID of the WmsInbound record
     * @param updatedData New data carrying quality info
     * @param modifier The user performing the update
     * @return The updated WmsInbound entity
     */
    @Transactional
    public WmsInbound updateInbound(Long id, WmsInbound updatedData, User modifierUser, boolean isAdmin) {
        INBOUND_HISTORY_BATCH.set(new java.util.ArrayList<>());
        try {
            return doUpdateInbound(id, updatedData, modifierUser, isAdmin);
        } finally {
            INBOUND_HISTORY_BATCH.remove();
        }
    }

    /**
     * 여러 건의 입고 품질 검사 정보를 단일 트랜잭션 및 이력 배치 버퍼로 일괄 수정합니다.
     *
     * @param updates      수정할 입고 엔티티 목록
     * @param modifierUser 수정자 사용자 엔티티
     * @param isAdmin      관리자 권한 여부
     * @return 수정된 입고 엔티티 목록
     */
    @Transactional
    public List<WmsInbound> updateInboundBatch(List<WmsInbound> updates, User modifierUser, boolean isAdmin) {
        if (updates == null || updates.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        INBOUND_HISTORY_BATCH.set(new java.util.ArrayList<>());
        try {
            List<WmsInbound> results = new java.util.ArrayList<>(updates.size());
            for (WmsInbound updatedData : updates) {
                if (updatedData.getId() != null) {
                    results.add(doUpdateInbound(updatedData.getId(), updatedData, modifierUser, isAdmin));
                }
            }
            return results;
        } finally {
            INBOUND_HISTORY_BATCH.remove();
        }
    }

    private WmsInbound doUpdateInbound(Long id, WmsInbound updatedData, User modifierUser, boolean isAdmin) {
        String modifier = modifierUser.getName() + " (" + (modifierUser.getCompanyName() != null ? modifierUser.getCompanyName() : "시스템") + ")";
        WmsInbound original = inboundRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("해당 입고 정보를 찾을 수 없습니다."));

        // 아래 try 는 예외를 400 으로 감싸므로 권한 거부는 먼저 판정한다.
        if (!ManufacturerScope.isManufacturer(modifierUser)) {
            requireApprovalForFinal(original, updatedData);
        }

        try {
            boolean isManufacturer = ManufacturerScope.isManufacturer(modifierUser);
            if (isManufacturer) {
                if (!ManufacturerScope.owns(modifierUser, original)) {
                    throw new RuntimeException("해당 입고 정보에 대한 수정 권한이 없습니다.");
                }
                updatedData = manufacturerChanges(original, updatedData);
                requireOwnCoaFiles(original, updatedData, modifierUser);
            }

            // 최종 검사 완료 상태에서는 관리자를 제외하고 더 이상 수정 불가
            if (!isAdmin && WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE.equals(original.getOverallStatus())) {
                throw new RuntimeException("최종 검사 완료 상태에서는 수정할 수 없습니다.");
            }
            
            String oldJson = auditLogService.toCompactJson(original);
            
            // 변경 이력 기록 (필드별 비교)
            compareAndSave(id, modifierUser, "itemCode", original.getItemCode(), updatedData.getItemCode());
            compareAndSave(id, modifierUser, "productName", original.getProductName(), updatedData.getProductName());
            compareAndSave(id, modifierUser, "manufacturer", original.getManufacturer(), updatedData.getManufacturer());
            compareAndSave(id, modifierUser, "quantity", original.getQuantity(), updatedData.getQuantity());
            compareAndSave(id, modifierUser, "inboundDate", original.getInboundDate(), updatedData.getInboundDate());
            compareAndSave(id, modifierUser, "overallStatus", original.getOverallStatus(), updatedData.getOverallStatus());
            compareAndSave(id, modifierUser, "lotNumber", original.getLotNumber(), updatedData.getLotNumber());
            compareAndSave(id, modifierUser, "expirationDate", original.getExpirationDate(), updatedData.getExpirationDate());
            compareAndSave(id, modifierUser, "mfgDate", original.getMfgDate(), updatedData.getMfgDate());
            compareAndSave(id, modifierUser, "specificGravity", original.getSpecificGravity(), updatedData.getSpecificGravity());
            compareAndSave(id, modifierUser, "remark", original.getRemark(), updatedData.getRemark());
            compareAndSave(id, modifierUser, "coaFileUrl", original.getCoaFileUrl(), updatedData.getCoaFileUrl());
            compareAndSave(id, modifierUser, "coaFileUrlEng", original.getCoaFileUrlEng(), updatedData.getCoaFileUrlEng());
            compareAndSave(id, modifierUser, "testReportNumbers", original.getTestReportNumbers(), updatedData.getTestReportNumbers());
            compareAndSave(id, modifierUser, "inboundInspectionStatus", original.getInboundInspectionStatus(), updatedData.getInboundInspectionStatus());
            compareAndSave(id, modifierUser, "inboundInspectionResult", original.getInboundInspectionResult(), updatedData.getInboundInspectionResult());
            compareAndSave(id, modifierUser, "controlSampleStatus", original.getControlSampleStatus(), updatedData.getControlSampleStatus());
            compareAndSave(id, modifierUser, "finalInspectionResult", original.getFinalInspectionResult(), updatedData.getFinalInspectionResult());
            compareAndSave(id, modifierUser, "qualityDecisionDate", original.getQualityDecisionDate(), updatedData.getQualityDecisionDate());
            compareAndSave(id, modifierUser, "coaDecisionDate", original.getCoaDecisionDate(), updatedData.getCoaDecisionDate());
            compareAndSave(id, modifierUser, "controlSampleRemarks", original.getControlSampleRemarks(), updatedData.getControlSampleRemarks());
            compareAndSave(id, modifierUser, "finalInspectionRemarks", original.getFinalInspectionRemarks(), updatedData.getFinalInspectionRemarks());
            compareAndSave(id, modifierUser, "mfrRemarks", original.getMfrRemarks(), updatedData.getMfrRemarks());

            // 필드 업데이트
            original.setItemCode(updatedData.getItemCode());
            original.setProductName(updatedData.getProductName());
            original.setManufacturer(updatedData.getManufacturer());
            if (updatedData.getQuantity() != null) original.setQuantity(updatedData.getQuantity());
            if (updatedData.getInboundDate() != null) original.setInboundDate(updatedData.getInboundDate());
            if (updatedData.getOverallStatus() != null) original.setOverallStatus(updatedData.getOverallStatus());
            
            original.setLotNumber(updatedData.getLotNumber());
            original.setExpirationDate(updatedData.getExpirationDate());
            if (updatedData.getMfgDate() != null) original.setMfgDate(updatedData.getMfgDate());
            original.setSpecificGravity(updatedData.getSpecificGravity());
            original.setRemark(updatedData.getRemark());
            original.setCoaFileUrl(updatedData.getCoaFileUrl());
            original.setCoaFileUrlEng(updatedData.getCoaFileUrlEng());
            original.setTestReportNumbers(updatedData.getTestReportNumbers());
            
            // 상태 및 결과 필드 업데이트
            original.setInboundInspectionStatus(updatedData.getInboundInspectionStatus());
            original.setInboundInspectionResult(updatedData.getInboundInspectionResult());
            original.setControlSampleStatus(updatedData.getControlSampleStatus());
            original.setFinalInspectionResult(updatedData.getFinalInspectionResult());
            original.setQualityDecisionDate(updatedData.getQualityDecisionDate());
            original.setCoaDecisionDate(updatedData.getCoaDecisionDate());

            original.setControlSampleRemarks(updatedData.getControlSampleRemarks());
            original.setFinalInspectionRemarks(updatedData.getFinalInspectionRemarks());
            original.setMfrRemarks(updatedData.getMfrRemarks());
            
            original.setLastModifiedBy(modifier);

            // 통합 상태 자동 업데이트 로직 (제조사 저장은 판정·상태를 바꾸지 않는다)
            if (!isManufacturer) {
                updateOverallStatus(original);
            }

            WmsInbound saved = inboundRepository.save(original);

            // 성적서 파일 등록 감지 시 미회신 성적서 요청 로그 회신완료(FULFILLED) 및 리드타임 자동 계산
            if (saved.getCoaFileUrl() != null && !saved.getCoaFileUrl().isBlank()) {
                try {
                    List<com.example.ims.entity.CoaRequestLog> pendingLogs = coaRequestLogRepository.findByInboundIdAndStatusNot(id, "FULFILLED");
                    java.time.LocalDateTime now = java.time.LocalDateTime.now();
                    for (com.example.ims.entity.CoaRequestLog plog : pendingLogs) {
                        plog.setStatus("FULFILLED");
                        plog.setFulfilledAt(now);
                        if (plog.getRequestedAt() != null) {
                            double hours = java.time.Duration.between(plog.getRequestedAt(), now).toMinutes() / 60.0;
                            plog.setLeadTimeHours(Math.round(hours * 10.0) / 10.0);
                        }
                        coaRequestLogRepository.save(plog);
                    }
                } catch (Exception ex) {
                    log.warn("Failed to update CoaRequestLog fulfillment for inbound {}: {}", id, ex.getMessage());
                }
            }
            
            // 글로벌 감사 로그 추가 (상세 정보 포함)
            eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                    .entityType("INBOUND")
                    .entityId(id)
                    .action("UPDATE")
                    .modifier(modifier)
                    .modifierId(modifierUser.getId())
                    .modifierUsername(modifierUser.getUsername())
                    .modifierName(modifierUser.getName())
                    .modifierCompany(modifierUser.getCompanyName())
                    .description("입고 품질 정보 수정: " + saved.getItemCode())
                    .oldEntity(oldJson)
                    .newEntity(saved)
                    .build());

            // [일괄 저장] 버퍼링된 변경 이력 일괄 영속화 (Single Batch Save)
            java.util.List<WmsInboundHistory> batch = INBOUND_HISTORY_BATCH.get();
            if (batch != null && !batch.isEmpty()) {
                historyRepository.saveAll(batch);
                batch.clear();
            }

            return saved;
        } catch (Exception e) {
            log.error("Failed to update quality report for inbound ID {}: {}", id, e.getMessage(), e);
            throw new RuntimeException("수정 중 오류 발생: " + e.getMessage(), e);
        }
    }

    /** 최종 판정 변경과 최종 완료 전이는 승인 칸이 있어야 한다. 자동 전이까지 미리 계산해 본다. */
    private void requireApprovalForFinal(WmsInbound original, WmsInbound requested) {
        WmsInbound after = new WmsInbound();
        org.springframework.beans.BeanUtils.copyProperties(original, after);
        if (requested.getOverallStatus() != null) after.setOverallStatus(requested.getOverallStatus());
        after.setInboundInspectionStatus(requested.getInboundInspectionStatus());
        after.setInboundInspectionResult(requested.getInboundInspectionResult());
        after.setControlSampleStatus(requested.getControlSampleStatus());
        after.setFinalInspectionResult(requested.getFinalInspectionResult());
        updateOverallStatus(after);

        boolean judged = !java.util.Objects.toString(original.getFinalInspectionResult(), "").trim()
                .equals(java.util.Objects.toString(after.getFinalInspectionResult(), "").trim());
        boolean completed = after.getOverallStatus() == WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE
                && original.getOverallStatus() != WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE;
        if ((judged || completed) && !permissionService.can("quality", "APPROVE")) {
            throw new org.springframework.security.access.AccessDeniedException("최종 판정과 최종 완료는 승인 권한이 필요합니다.");
        }
    }

    /** 제조사는 이 입고 건에 이미 있던 주소와 자사가 올린 파일만 성적서로 연결할 수 있다. */
    private void requireOwnCoaFiles(WmsInbound original, WmsInbound changed, User user) {
        java.util.Set<String> kept = new java.util.HashSet<>(fileUrls(original.getCoaFileUrl()));
        kept.addAll(fileUrls(original.getCoaFileUrlEng()));
        java.util.stream.Stream.concat(fileUrls(changed.getCoaFileUrl()).stream(), fileUrls(changed.getCoaFileUrlEng()).stream())
                .filter(url -> !kept.contains(url))
                .filter(url -> fileStorageService.ownedFileName(url, user, "/uploads/").isEmpty())
                .findAny()
                .ifPresent(url -> {
                    throw new org.springframework.security.access.AccessDeniedException("본인 회사가 올린 파일만 연결할 수 있습니다.");
                });
    }

    private static java.util.List<String> fileUrls(String joined) {
        return joined == null ? java.util.List.of() : java.util.Arrays.stream(joined.split(","))
                .map(String::trim)
                .filter(url -> !url.isEmpty())
                .toList();
    }

    /** 기존 값에 제조사가 입력하는 항목만 덮어쓴 값 */
    private static WmsInbound manufacturerChanges(WmsInbound original, WmsInbound requested) {
        WmsInbound merged = new WmsInbound();
        org.springframework.beans.BeanUtils.copyProperties(original, merged);
        merged.setSpecificGravity(requested.getSpecificGravity());
        merged.setCoaDecisionDate(requested.getCoaDecisionDate());
        merged.setTestReportNumbers(requested.getTestReportNumbers());
        merged.setMfrRemarks(requested.getMfrRemarks());
        merged.setRemark(requested.getRemark());
        merged.setCoaFileUrl(requested.getCoaFileUrl());
        merged.setCoaFileUrlEng(requested.getCoaFileUrlEng());
        return merged;
    }

    /** 사내 사용자는 모두, 제조사는 자사 입고 건만 */
    public boolean isInboundVisible(Long inboundId, User user) {
        return !ManufacturerScope.isManufacturer(user) || inboundRepository.findById(inboundId)
                .filter(inbound -> ManufacturerScope.owns(user, inbound))
                .isPresent();
    }

    private static final ThreadLocal<java.util.List<WmsInboundHistory>> INBOUND_HISTORY_BATCH = new ThreadLocal<>();

    private void compareAndSave(Long inboundId, User user, String field, Object oldVal, Object newVal) {
        String sOld = (oldVal == null || oldVal.toString().trim().isEmpty()) ? "" : oldVal.toString().trim();
        String sNew = (newVal == null || newVal.toString().trim().isEmpty()) ? "" : newVal.toString().trim();

        if (!sOld.equals(sNew)) {
            String company = user.getCompanyName() != null ? user.getCompanyName() : "시스템";
            String modifierName = user.getName() + " (" + company + ")";
            WmsInboundHistory history = WmsInboundHistory.builder()
                    .wmsInboundId(inboundId)
                    .modifier(modifierName)
                    .modifierId(user.getId())
                    .modifierUsername(user.getUsername())
                    .modifierName(user.getName())
                    .modifierCompany(user.getCompanyName())
                    .fieldName(field)
                    .oldValue(sOld)
                    .newValue(sNew)
                    .changeLog(null) // 개별 필드 기반으로 표시하므로 null 처리
                    .build();

            java.util.List<WmsInboundHistory> batch = INBOUND_HISTORY_BATCH.get();
            if (batch != null) {
                batch.add(history);
            } else {
                historyRepository.save(history);
            }
        }
    }

    /**
     * Automatically advance the overall status step based on sub-inspection states.
     * 1. If Inbound Inspection is COMPLETE -> STEP2.
     * 2. If Control Sample is IN PROGRESS -> STEP3.
     * 3. If Control Sample is COMPLETE -> STEP4.
     * 4. If all results are evaluated (not processing) -> STEP5.
     * 
     * 하위 검사 단계의 상태(검사 중, 검사 완료)와 판정 결과(적합, 부적합, 판정 중)를 종합하여
     * 전체 통합 진행 상태(Overall Status)를 자동으로 다음 단계로 승급 처리합니다.
     * 
     * @param inbound The WmsInbound entity to update
     */
    private void updateOverallStatus(WmsInbound inbound) {
        String inboundStatus = inbound.getInboundInspectionStatus();
        String inboundResult = inbound.getInboundInspectionResult();
        String controlStatus = inbound.getControlSampleStatus();
        String finalResult = inbound.getFinalInspectionResult();

        // 1. 입고 검사 완료 기준 (결과가 판정 중이 아니어야 함)
        if ("검사 완료".equals(inboundStatus) && !"판정 중".equals(inboundResult)) {
            inbound.setOverallStatus(WmsInbound.OverallStatus.STEP2_INBOUND_COMPLETE);
        }

        // 2. 관리품 확인 중 기준
        if ("검사 중".equals(controlStatus)) {
            inbound.setOverallStatus(WmsInbound.OverallStatus.STEP3_CONTROL_CHECKING);
        }

        // 3. 관리품 완료 기준 (결과가 판정 중이 아니어야 함)
        if ("검사 완료".equals(controlStatus) && !"판정 중".equals(finalResult)) {
            inbound.setOverallStatus(WmsInbound.OverallStatus.STEP4_CONTROL_COMPLETE);
        }

        // 4. 최종 검사 완료 기준
        // 관리품까지 완료되고 모든 결과가 판정된 경우 최종 완료로 자동 전환 고려 가능
        if ("검사 완료".equals(controlStatus) && !"판정 중".equals(finalResult) && finalResult != null && !finalResult.isEmpty()) {
            // STEP4와 STEP5의 구분을 위해 명시적으로 '최종' 느낌을 주는 로직 (여기서는 관리품 완료와 최종 완료를 일단 업무 흐름에 따라 매핑)
            inbound.setOverallStatus(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE);
            if (inbound.getQualityDecisionDate() == null || inbound.getQualityDecisionDate().trim().isEmpty()) {
                inbound.setQualityDecisionDate(java.time.LocalDate.now().toString());
            }
        }
    }

    /**
     * 입고 건을 최종 검사 완료(STEP5_FINAL_COMPLETE) 상태로 확정하고 감사 로그 및 이력을 기록합니다.
     *
     * @param id       입고 ID
     * @param modifier 처리자 사용자명
     */
    @Transactional
    public void completeInspection(Long id, String modifier) {
        WmsInbound inbound = inboundRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Inbound entry not found"));
        
        String oldJson = auditLogService.toCompactJson(inbound);
        inbound.setOverallStatus(WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE);
        inbound.setLastModifiedBy(modifier);
        WmsInbound saved = inboundRepository.save(inbound);

        User user = userRepository.findByUsername(modifier).orElse(null);
        Long modifierId = null;
        String modifierNameOnly = null;
        String modifierCompany = null;
        if (user != null) {
            modifierId = user.getId();
            modifierNameOnly = user.getName();
            modifierCompany = user.getCompanyName();
        }

        // [추가] 글로벌 감사 로그 기록
        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("INBOUND")
                .entityId(id)
                .action("FINAL_DECISION")
                .modifier(inbound.getLastModifiedBy())
                .modifierId(modifierId)
                .modifierUsername(modifier)
                .modifierName(modifierNameOnly)
                .modifierCompany(modifierCompany)
                .description("시장출하 적부 판정 완료 (Step 5)")
                .oldEntity(oldJson)
                .newEntity(saved)
                .build());

        WmsInboundHistory history = WmsInboundHistory.builder()
                .wmsInboundId(id)
                .modifier(inbound.getLastModifiedBy())
                .modifierId(modifierId)
                .modifierUsername(modifier)
                .modifierName(modifierNameOnly)
                .modifierCompany(modifierCompany)
                .fieldName("STATUS")
                .newValue("STEP5_FINAL_COMPLETE")
                .changeLog("최종 검사 완료 처리 (수정 잠금)")
                .build();
        historyRepository.save(history);
    }

    /**
     * 입고 품질 검사 내역을 논리 삭제(Soft Delete)하고 감사 이벤트를 발행합니다.
     *
     * @param id           입고 ID
     * @param modifierUser 삭제 요청자 사용자 엔티티
     */
    @Transactional
    public void deleteInbound(Long id, User modifierUser) {
        WmsInbound inbound = inboundRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("해당 입고 정보를 찾을 수 없습니다."));
        // 확정된 입고 건은 수정과 같은 기준으로 관리자만 삭제한다.
        if (inbound.getOverallStatus() == WmsInbound.OverallStatus.STEP5_FINAL_COMPLETE
                && !com.example.ims.config.RoleConstants.isSystemAdmin(modifierUser.getRole())) {
            throw new org.springframework.security.access.AccessDeniedException("최종 검사 완료 건은 관리자만 삭제할 수 있습니다.");
        }
        
        String modifier = modifierUser.getName() + " (" + (modifierUser.getCompanyName() != null ? modifierUser.getCompanyName() : "시스템") + ")";
        String oldJson = auditLogService.toCompactJson(inbound);
        
        inbound.setDeleted(true);
        inbound.setDeletedAt(java.time.LocalDateTime.now());
        inboundRepository.save(inbound);
        
        // 글로벌 감사 로그 기록
        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("INBOUND")
                .entityId(id)
                .action("DELETE")
                .modifier(modifier)
                .modifierId(modifierUser.getId())
                .modifierUsername(modifierUser.getUsername())
                .modifierName(modifierUser.getName())
                .modifierCompany(modifierUser.getCompanyName())
                .description("입고 품질 정보 삭제 (소프트 삭제): " + inbound.getGrnNumber())
                .oldEntity(oldJson)
                .newEntity(inbound)
                .build());
    }

    /**
     * 특정 입고 건의 변경 이력을 제조사 소유권 검증 후 최신순으로 조회합니다.
     *
     * @param inboundId 입고 ID
     * @param user      요청 사용자 엔티티
     * @return 변경 이력 목록
     */
    public List<WmsInboundHistory> getInboundHistory(Long inboundId, User user) {
        WmsInbound inbound = inboundRepository.findById(inboundId).orElse(null);
        if (inbound == null) {
            return java.util.Collections.emptyList();
        }
        
        if (ManufacturerScope.isManufacturer(user) && !ManufacturerScope.owns(user, inbound)) {
            return java.util.Collections.emptyList();
        }
        return historyRepository.findByWmsInboundIdOrderByModifiedAtDesc(inboundId);
    }

    /**
     * 입고 ID에 연결된 품질 리포트를 조회합니다.
     *
     * @param inboundId 입고 ID
     * @return 품질 리포트 엔티티 (없으면 {@code null})
     */
    public QualityReport getReportByInboundId(Long inboundId) {
        return qualityReportRepository.findByWmsInboundId(inboundId).orElse(null);
    }

    /**
     * [고도화] 입고 품질 검사 목록을 엑셀 파일로 추출합니다.
     */
    public byte[] exportInbound(String username, String companyName, String startDate, String endDate, String itemCode, String productName, String lotNumber, String manufacturer, String grnNumber) throws java.io.IOException {
        java.time.LocalDateTime start = null;
        java.time.LocalDateTime end = null;
        java.time.ZoneId kst = java.time.ZoneId.of("Asia/Seoul");
        
        if (startDate != null && !startDate.isEmpty()) {
            start = java.time.LocalDate.parse(startDate).atStartOfDay(kst).toLocalDateTime();
        }
        if (endDate != null && !endDate.isEmpty()) {
            end = java.time.LocalDate.parse(endDate).atTime(23, 59, 59, 999999999).atZone(kst).toLocalDateTime();
        }

        // [컨테이너 OOM 방어] 시작/종료일자 미지정 시 설정된 기본 개월 수(기본 6개월)로 안전 바운드 설정
        if (start == null && end == null) {
            start = java.time.LocalDate.now().minusMonths(exportDefaultMonths).atStartOfDay(kst).toLocalDateTime();
            end = java.time.LocalDateTime.now(kst);
        }

        List<WmsInbound> data = wmsService.searchInbound(companyName, start, end, itemCode, productName, lotNumber, manufacturer, "", grnNumber);
        
        // [컨테이너 OOM 방어] 최대 exportMaxLimit(기본 5,000건) 제한 (초과 시 절삭)
        if (data.size() > exportMaxLimit) {
            log.warn("[EXPORT-SAFETY] Inbound export count ({}) exceeds limit ({}). Truncating to prevent OOM.", data.size(), exportMaxLimit);
            data = data.subList(0, exportMaxLimit);
        }
        
        // [감사 로그] 엑셀 다운로드 이력 기록
        User userObj = userRepository.findByUsername(username).orElse(null);
        String modifierName = username;
        Long modifierId = null;
        String modifierNameOnly = null;
        String modifierCompany = null;
        
        if (userObj != null) {
            modifierName = userObj.getName() + " (" + (userObj.getCompanyName() != null ? userObj.getCompanyName() : "시스템") + ")";
            modifierId = userObj.getId();
            modifierNameOnly = userObj.getName();
            modifierCompany = userObj.getCompanyName();
        }

        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("QUALITY_INBOUND")
                .entityId(0L)
                .action("EXPORT")
                .modifier(modifierName)
                .modifierId(modifierId)
                .modifierUsername(username)
                .modifierName(modifierNameOnly)
                .modifierCompany(modifierCompany)
                .description("입고 품질 검사 엑셀 다운로드 수행 (내역: " + data.size() + "건)")
                .build());

        String[] headers = {
            "상태", "입고번호", "입고일자", "품목코드", "제품명", "제조사", "수량", "LOT번호",
            "비중", "성적서번호", "성적서판정일", "입고검사단계", "입고검사결과", "관리품확인", "완제품결과", "판정일"
        };
        
        return excelExportService.exportToExcel("입고품질검사", headers, data, i -> new Object[]{
            i.getOverallStatus() != null ? i.getOverallStatus().toString() : "-", 
            i.getGrnNumber(), i.getInboundDate() != null ? i.getInboundDate().toString() : "-",
            i.getItemCode(), i.getProductName(), i.getManufacturer(), i.getQuantity(), i.getLotNumber(), 
            i.getSpecificGravity() != null ? i.getSpecificGravity() : "-", 
            i.getTestReportNumbers(), i.getCoaDecisionDate() != null ? i.getCoaDecisionDate().toString() : "-",
            i.getInboundInspectionStatus(), i.getInboundInspectionResult(), i.getControlSampleStatus(), i.getFinalInspectionResult(),
            i.getQualityDecisionDate() != null ? i.getQualityDecisionDate().toString() : "-"
        });
    }
    /**
     * [QMS Master] Import inbound data from Excel file.
     * Uses Apache POI for XSSF parsing.
     * 
     * @param file The multipart Excel file
     * @return Number of imported rows
     * @throws java.io.IOException if file reading fails
     */
    @Transactional
    public int importInboundExcel(org.springframework.web.multipart.MultipartFile file) throws java.io.IOException {
        int count = 0;
        try (java.io.InputStream is = file.getInputStream();
             org.apache.poi.ss.usermodel.Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook(is)) {
            
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.getSheetAt(0);
            java.util.Iterator<org.apache.poi.ss.usermodel.Row> rows = sheet.iterator();
            
            // Skip header
            if (rows.hasNext()) rows.next();
            
            while (rows.hasNext()) {
                org.apache.poi.ss.usermodel.Row row = rows.next();
                if (isRowEmpty(row)) continue;
                
                WmsInbound inbound = new WmsInbound();
                
                // Column 0: Date (Expected YYYY-MM-DD or Date type)
                org.apache.poi.ss.usermodel.Cell dateCell = row.getCell(0);
                if (dateCell != null) {
                    if (dateCell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC && org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(dateCell)) {
                        inbound.setInboundDate(dateCell.getLocalDateTimeCellValue());
                    } else {
                        try {
                            String dateStr = getCellValueAsString(dateCell);
                            if (dateStr != null && !dateStr.isEmpty()) {
                                inbound.setInboundDate(java.time.LocalDate.parse(dateStr).atStartOfDay());
                            }
                        } catch (Exception ignored) {}
                    }
                }
                
                // Column 1: Item Code (Mandatory)
                String itemCode = getCellValueAsString(row.getCell(1));
                if (itemCode == null || itemCode.trim().isEmpty()) continue;
                inbound.setItemCode(itemCode.trim());
                
                // Column 2: Product Name (Optional, auto-fills from Product Master if empty)
                String productName = getCellValueAsString(row.getCell(2));
                inbound.setProductName(productName != null ? productName.trim() : null);
                
                // Column 3: Quantity
                org.apache.poi.ss.usermodel.Cell qtyCell = row.getCell(3);
                if (qtyCell != null) {
                    if (qtyCell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC) {
                        inbound.setQuantity((int) qtyCell.getNumericCellValue());
                    } else {
                        try {
                            String qtyStr = getCellValueAsString(qtyCell).replaceAll("[^0-9]", "");
                            if (!qtyStr.isEmpty()) {
                                inbound.setQuantity(Integer.parseInt(qtyStr));
                            }
                        } catch (Exception ignored) {}
                    }
                }
                
                // Column 4: Manufacturer
                String manufacturer = getCellValueAsString(row.getCell(4));
                inbound.setManufacturer(manufacturer != null ? manufacturer.trim() : null);
                
                // Column 5: Lot Number
                String lotNumber = getCellValueAsString(row.getCell(5));
                inbound.setLotNumber(lotNumber != null ? lotNumber.trim() : null);
                
                // Column 6: Remark
                String remark = getCellValueAsString(row.getCell(6));
                inbound.setRemark(remark != null ? remark.trim() : null);
                
                // [QMS Logic] Auto-fill Product Name from Product Master if missing in Excel
                if (inbound.getProductName() == null || inbound.getProductName().isEmpty()) {
                    productRepository.findByItemCode(inbound.getItemCode())
                            .ifPresent(p -> inbound.setProductName(p.getProductName()));
                }
                
                // Default status for imported items
                inbound.setOverallStatus(WmsInbound.OverallStatus.STEP1_WAITING);
                
                // Save via WmsService to trigger GRN auto-generation and Audit Log events
                wmsService.saveWmsInbound(inbound);
                count++;
            }
        }
        return count;
    }

    private String getCellValueAsString(org.apache.poi.ss.usermodel.Cell cell) {
        if (cell == null) return "";
        switch (cell.getCellType()) {
            case STRING: return cell.getStringCellValue();
            case NUMERIC: 
                if (org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                double val = cell.getNumericCellValue();
                if (val == (long) val) return String.valueOf((long) val);
                return String.valueOf(val);
            case BOOLEAN: return String.valueOf(cell.getBooleanCellValue());
            case FORMULA: 
                try {
                    return cell.getStringCellValue();
                } catch (Exception e) {
                    return String.valueOf(cell.getNumericCellValue());
                }
            case BLANK: return "";
            default: return "";
        }
    }

    private boolean isRowEmpty(org.apache.poi.ss.usermodel.Row row) {
        if (row == null) return true;
        if (row.getLastCellNum() <= 0) return true;
        for (int c = row.getFirstCellNum(); c < row.getLastCellNum(); c++) {
            org.apache.poi.ss.usermodel.Cell cell = row.getCell(c);
            if (cell != null && cell.getCellType() != org.apache.poi.ss.usermodel.CellType.BLANK) {
                String val = getCellValueAsString(cell);
                if (val != null && !val.trim().isEmpty()) return false;
            }
        }
        return true;
    }

    /**
     * [QMS Master] Generate a standard Excel template for inbound data import.
     */
    public byte[] getImportTemplate() throws java.io.IOException {
        try (org.apache.poi.ss.usermodel.Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.createSheet("ImportTemplate");
            org.apache.poi.ss.usermodel.Row header = sheet.createRow(0);
            
            String[] headers = {"입고일자 (YYYY-MM-DD)", "품목코드", "제품명 (선택)", "수량", "제조사", "LOT번호", "비고"};
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            
            // Add a sample row
            org.apache.poi.ss.usermodel.Row sample = sheet.createRow(1);
            sample.createCell(0).setCellValue(java.time.LocalDate.now().toString());
            sample.createCell(1).setCellValue("ITEM-CODE-001");
            sample.createCell(2).setCellValue("샘플 제품명");
            sample.createCell(3).setCellValue(100);
            sample.createCell(4).setCellValue("샘플 제조사");
            sample.createCell(5).setCellValue("LOT-SAMPLE-01");
            sample.createCell(6).setCellValue("샘플 비고입니다.");

            workbook.write(out);
            return out.toByteArray();
        }
    }

    /**
     * 기간 내 COA 미등록 입고 건을 제조사별로 취합하여 비동기 배치 메일을 발송하고 요청 로그를 저장합니다.
     *
     * @param startDate 조회 시작일
     * @param endDate   조회 종료일
     * @return 발송 결과 요약 맵
     */
    @Transactional
    public java.util.Map<String, Object> sendCoaRequestEmails(java.time.LocalDate startDate, java.time.LocalDate endDate) {
        return sendCoaRequestEmails(startDate, endDate, null);
    }

    /**
     * 수동 지정 이메일 맵을 우선 적용하여 COA 미등록 입고 건 제조사들에 비동기 배치 메일을 발송합니다.
     *
     * @param startDate    조회 시작일
     * @param endDate      조회 종료일
     * @param customEmails 제조사명별 수동 이메일 맵 (선택)
     * @return 성공/실패/스킵 건수 및 미등록 제조사 목록을 담은 결과 맵
     */
    @Transactional
    public java.util.Map<String, Object> sendCoaRequestEmails(java.time.LocalDate startDate, java.time.LocalDate endDate, java.util.Map<String, String> customEmails) {
        java.time.LocalDateTime start = startDate.atStartOfDay();
        java.time.LocalDateTime end = endDate.atTime(23, 59, 59);

        List<WmsInbound> missingInbounds = inboundRepository.findMissingCoaInDateRange(start, end);
        java.util.Map<String, Object> result = new java.util.HashMap<>();
        if (missingInbounds.isEmpty()) {
            result.put("successCount", 0);
            result.put("failureCount", 0);
            result.put("noEmailManufacturers", java.util.Collections.emptyList());
            return result;
        }

        // Group by manufacturer
        java.util.Map<String, List<WmsInbound>> grouped = missingInbounds.stream()
                .filter(w -> w.getManufacturer() != null && !w.getManufacturer().trim().isEmpty())
                .collect(java.util.stream.Collectors.groupingBy(WmsInbound::getManufacturer));

        int success = 0;
        int failure = 0;
        List<String> noEmailManufacturers = new java.util.ArrayList<>();
        List<com.example.ims.entity.CoaRequestLog> logsToSave = new java.util.ArrayList<>();
        List<EmailSender.EmailBatchItem> emailsToSend = new java.util.ArrayList<>();

        // 루프 내 N+1 조회 제거: customEmails에 없는 제조사가 있을 경우에만 단일 배치 조회로 Map 캐싱
        boolean needsLookup = customEmails == null || grouped.keySet().stream().anyMatch(k -> !customEmails.containsKey(k));
        java.util.Map<String, String> mfrMasterEmailMap = new java.util.HashMap<>();
        java.util.Map<String, String> mfrUserEmailMap = new java.util.HashMap<>();
        if (needsLookup) {
            for (com.example.ims.entity.Manufacturer m : manufacturerRepository.findByActiveTrueAndDeletedFalse()) {
                if (m.getName() != null && m.getEmail() != null && !m.getEmail().trim().isEmpty()) {
                    mfrMasterEmailMap.putIfAbsent(m.getName().trim(), m.getEmail().trim());
                }
            }
            for (User u : userRepository.findByEnabledTrueAndEmailIsNotNull()) {
                if (u.getCompanyName() != null && u.getRole() != null && u.getRole().contains("ROLE_MANUFACTURER")
                        && !u.getEmail().trim().isEmpty()) {
                    mfrUserEmailMap.putIfAbsent(u.getCompanyName().trim(), u.getEmail().trim());
                }
            }
        }

        String mailSubject = "[QMS] 시험성적서(COA) 등록 요청의 건 (" + startDate.toString() + " ~ " + endDate.toString() + ")";
        java.time.LocalDateTime reqTime = java.time.LocalDateTime.now();

        for (java.util.Map.Entry<String, List<WmsInbound>> entry : grouped.entrySet()) {
            String mfrName = entry.getKey();
            List<WmsInbound> items = entry.getValue();

            // 0순위: 수동 입력된 이메일 (프론트엔드 모달에서 편집한 메일 주소)
            // customEmails에 키가 존재하는데 값이 비어 있으면 발송 제외(스킵) 처리
            String targetEmail = null;
            if (customEmails != null && customEmails.containsKey(mfrName)) {
                String customVal = customEmails.get(mfrName);
                if (customVal == null || customVal.trim().isEmpty()) {
                    noEmailManufacturers.add(mfrName);
                    continue;
                }
                targetEmail = customVal.trim();
            } else {
                // 1순위: Manufacturer.email (사전 캐시 Map 조회)
                targetEmail = mfrMasterEmailMap.get(mfrName.trim());
                // 2순위 (폴백): User.companyName + ROLE_MANUFACTURER
                if (targetEmail == null || targetEmail.isEmpty()) {
                    targetEmail = mfrUserEmailMap.get(mfrName.trim());
                }
            }

            if (targetEmail == null || targetEmail.trim().isEmpty()) {
                noEmailManufacturers.add(mfrName);
                continue;
            }


            // HTML 테이블 메일 템플릿 작성
            StringBuilder html = new StringBuilder();
            html.append("<html><body style=\"font-family: 'Malgun Gothic', sans-serif; line-height: 1.6; color: #333;\">");
            html.append("<div style=\"max-width: 700px; margin: 0 auto; padding: 20px; border: 1px solid #e2e8f0; border-radius: 12px;\">");
            html.append("<h2 style=\"color: #0f172a; border-bottom: 2px solid #cbd5e1; padding-bottom: 10px;\">시험성적서(COA) 제출 요청 공문</h2>");
            html.append("<p>안녕하세요, <b>").append(mfrName).append("</b> 품질관리 담당자님.</p>");
            html.append("<p>통합 품질 관리 시스템(QMS) 확인 결과, 아래 입고 제품들의 <b>시험성적서(COA)가 등록되지 않았습니다.</b></p>");
            html.append("<p>확인 후 QMS 시스템에 접속하시어 빠른 시일 내에 성적서 PDF 파일을 업로드해 주시기 바랍니다.</p>");
            
            html.append("<table style=\"width: 100%; border-collapse: collapse; margin: 20px 0; font-size: 13px;\">");
            html.append("<thead><tr style=\"background-color: #f8fafc; border-bottom: 2px solid #cbd5e1;\">");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: left;\">입고일자</th>");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: left;\">입고번호</th>");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: left;\">품목코드</th>");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: left;\">제품명</th>");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: left;\">LOT 번호</th>");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: right;\">입고수량</th>");
            html.append("</tr></thead><tbody>");

            for (WmsInbound item : items) {
                String dateStr = item.getInboundDate() != null ? item.getInboundDate().toLocalDate().toString() : "-";
                html.append("<tr>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1;\">").append(dateStr).append("</td>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1;\">").append(item.getGrnNumber() != null ? item.getGrnNumber() : "").append("</td>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1;\">").append(item.getItemCode()).append("</td>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1;\">").append(item.getProductName()).append("</td>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1;\">").append(item.getLotNumber() != null ? item.getLotNumber() : "-").append("</td>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1; text-align: right;\">")
                        .append(item.getQuantity() != null ? String.format("%,d", item.getQuantity()) : "0").append("</td>");
                html.append("</tr>");
            }
            html.append("</tbody></table>");
            html.append("<p>※ 본 안내는 QMS 시스템에서 자동 추출되어 발송되었습니다.</p>");
            html.append("</div></body></html>");

            for (String address : RecipientGuard.split(List.of(targetEmail))) {
                emailsToSend.add(new EmailSender.EmailBatchItem(address, mailSubject, html.toString()));
            }
            success++;

            for (WmsInbound item : items) {
                logsToSave.add(com.example.ims.entity.CoaRequestLog.builder()
                        .inboundId(item.getId())
                        .grnNumber(item.getGrnNumber())
                        .itemCode(item.getItemCode())
                        .productName(item.getProductName())
                        .lotNumber(item.getLotNumber())
                        .manufacturer(mfrName)
                        .recipientEmail(targetEmail)
                        .requestedAt(reqTime)
                        .requestedBy("품질관리팀")
                        .status("REQUESTED")
                        .reminderCount(0)
                        .build());
            }
        }

        // 한 곳이라도 확인이 필요하면 아무에게도 보내지 않고 이력도 남기지 않는다.
        recipientGuard.require(logsToSave.stream()
                .map(l -> java.util.Map.entry(l.getManufacturer(), l.getRecipientEmail()))
                .distinct()
                .map(e -> RecipientGuard.Target.of(e.getKey(), e.getValue()))
                .toList(), "COA_REQUEST", null);

        if (!emailsToSend.isEmpty()) {
            try {
                emailService.sendCustomEmailBatchAsync(emailsToSend);
            } catch (Exception e) {
                log.error("[COA REQUEST] Failed to dispatch COA batch email ({} recipients): {}", emailsToSend.size(), e.getMessage());
                failure += success;
                success = 0;
            }
        }

        if (!logsToSave.isEmpty()) {
            batchInsertCoaRequestLogs(logsToSave);
        }

        result.put("successCount", success);
        result.put("failureCount", failure);
        result.put("skippedCount", noEmailManufacturers.size());
        result.put("savedLogCount", logsToSave.size());
        result.put("noEmailManufacturers", noEmailManufacturers);
        result.put("message", String.format("성적서 요청 처리 완료: 발송 성공 %d개사, 실패 %d개사, 이메일 미입력 스킵 %d개사",
                success, failure, noEmailManufacturers.size()));
        return result;
    }

    /**
     * GenerationType.IDENTITY 제약으로 JPA saveAll 배치가 작동하지 않는 병목을 해소하기 위해
     * JdbcTemplate.batchUpdate(청크 150건)로 PostgreSQL 및 H2 호환 일괄 INSERT를 수행합니다.
     */
    private void batchInsertCoaRequestLogs(List<com.example.ims.entity.CoaRequestLog> logs) {
        if (logs == null || logs.isEmpty()) return;
        if (jdbcTemplate == null) {
            coaRequestLogRepository.saveAll(logs);
            return;
        }
        final String sql = "INSERT INTO coa_request_logs " +
                "(inbound_id, grn_number, item_code, product_name, lot_number, manufacturer, " +
                "recipient_email, requested_at, requested_by, status, reminder_count, is_deleted) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        final int chunkSize = 150;
        for (int i = 0; i < logs.size(); i += chunkSize) {
            List<com.example.ims.entity.CoaRequestLog> chunk = logs.subList(i, Math.min(i + chunkSize, logs.size()));
            jdbcTemplate.batchUpdate(sql, chunk, chunk.size(), (ps, item) -> {
                if (item.getInboundId() != null) {
                    ps.setLong(1, item.getInboundId());
                } else {
                    ps.setNull(1, java.sql.Types.BIGINT);
                }
                ps.setString(2, item.getGrnNumber());
                ps.setString(3, item.getItemCode());
                ps.setString(4, item.getProductName());
                ps.setString(5, item.getLotNumber());
                ps.setString(6, item.getManufacturer());
                ps.setString(7, item.getRecipientEmail());
                ps.setTimestamp(8, java.sql.Timestamp.valueOf(
                        item.getRequestedAt() != null ? item.getRequestedAt() : java.time.LocalDateTime.now()));
                ps.setString(9, item.getRequestedBy());
                ps.setString(10, item.getStatus() != null ? item.getStatus() : "REQUESTED");
                ps.setInt(11, item.getReminderCount() != null ? item.getReminderCount() : 0);
                ps.setBoolean(12, Boolean.TRUE.equals(item.getIsDeleted()));
            });
        }
    }

    /**
     * COA 요청 메일 발송 전 제조사별 수신 이메일 출처와 대상 품목 목록을 미리보기로 조회합니다.
     *
     * @param startDate 조회 시작일
     * @param endDate   조회 종료일
     * @return 제조사별 이메일 및 대상 품목 상세 목록
     */
    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> getCoaRequestPreview(java.time.LocalDate startDate, java.time.LocalDate endDate) {
        java.time.LocalDateTime start = startDate.atStartOfDay();
        java.time.LocalDateTime end = endDate.atTime(23, 59, 59);

        List<WmsInbound> missingInbounds = inboundRepository.findMissingCoaInDateRange(start, end);
        List<java.util.Map<String, Object>> result = new java.util.ArrayList<>();
        if (missingInbounds.isEmpty()) {
            return result;
        }

        // Group by manufacturer
        java.util.Map<String, List<WmsInbound>> grouped = missingInbounds.stream()
                .filter(w -> w.getManufacturer() != null && !w.getManufacturer().trim().isEmpty())
                .collect(java.util.stream.Collectors.groupingBy(WmsInbound::getManufacturer));

        for (java.util.Map.Entry<String, List<WmsInbound>> entry : grouped.entrySet()) {
            String mfrName = entry.getKey();
            List<WmsInbound> items = entry.getValue();

            // 이메일 주소 찾기 및 소스 분류
            String targetEmail = null;
            String emailSource = "미등록";
            
            java.util.Optional<com.example.ims.entity.Manufacturer> mfrOpt = manufacturerRepository.findByName(mfrName);
            if (mfrOpt.isPresent() && mfrOpt.get().getEmail() != null && !mfrOpt.get().getEmail().trim().isEmpty()) {
                targetEmail = mfrOpt.get().getEmail();
                emailSource = "제조사 등록 이메일";
            }

            if (targetEmail == null || targetEmail.trim().isEmpty()) {
                List<User> users = userRepository.findByCompanyName(mfrName);
                targetEmail = users.stream()
                        .filter(u -> u.getRole() != null && u.getRole().contains("MANUFACTURER"))
                        .map(User::getEmail)
                        .filter(e -> e != null && !e.trim().isEmpty())
                        .findFirst()
                        .orElse(null);
                if (targetEmail != null) {
                    emailSource = "사용자 계정 이메일";
                }
            }

            java.util.Map<String, Object> mfrPreview = new java.util.HashMap<>();
            mfrPreview.put("manufacturerName", mfrName);
            mfrPreview.put("email", targetEmail != null ? targetEmail : "");
            mfrPreview.put("emailSource", emailSource);
            
            // 품목 간소화 리스트 작성
            List<java.util.Map<String, Object>> itemDetails = new java.util.ArrayList<>();
            for (WmsInbound item : items) {
                java.util.Map<String, Object> itemMap = new java.util.HashMap<>();
                itemMap.put("inboundDate", item.getInboundDate() != null ? item.getInboundDate().toLocalDate().toString() : "");
                itemMap.put("grnNumber", item.getGrnNumber() != null ? item.getGrnNumber() : "");
                itemMap.put("itemCode", item.getItemCode());
                itemMap.put("productName", item.getProductName());
                itemMap.put("lotNumber", item.getLotNumber() != null ? item.getLotNumber() : "");
                itemMap.put("quantity", item.getQuantity() != null ? item.getQuantity() : 0);
                itemDetails.add(itemMap);
            }
            mfrPreview.put("items", itemDetails);
            result.add(mfrPreview);
        }
        return result;
    }

    /**
     * COA 요청 이력 및 회신율/평균 리드타임 요약 KPI를 조건 검색합니다.
     *
     * @param manufacturer 제조사 필터 (선택)
     * @param status       상태 필터 (선택)
     * @param startDate    요청 시작일 (선택)
     * @param endDate      요청 종료일 (선택)
     * @return 요약 KPI 및 요청 로그 목록을 담은 맵
     */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getCoaRequestHistory(String manufacturer, String status, java.time.LocalDate startDate, java.time.LocalDate endDate) {
        return coaRequestHistory(manufacturer, null, status, startDate, endDate);
    }

    /** 제조사 계정용: 자사(회사명 전체 일치) 이력만 조회합니다. */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getCoaRequestHistoryFor(com.example.ims.entity.User manufacturerUser, String status, java.time.LocalDate startDate, java.time.LocalDate endDate) {
        return coaRequestHistory(null, manufacturerUser, status, startDate, endDate);
    }

    private java.util.Map<String, Object> coaRequestHistory(String manufacturer, com.example.ims.entity.User manufacturerUser,
            String status, java.time.LocalDate startDate, java.time.LocalDate endDate) {
        java.time.LocalDateTime start = startDate != null ? startDate.atStartOfDay() : null;
        java.time.LocalDateTime end = endDate != null ? endDate.atTime(23, 59, 59) : null;
        String cleanManufacturer = (manufacturer != null && !manufacturer.isBlank()
                && !"ALL".equalsIgnoreCase(manufacturer.trim()) && !"전체".equals(manufacturer.trim()))
                ? manufacturer.trim() : null;
        String cleanStatus = (status != null && !status.isBlank()
                && !"ALL".equalsIgnoreCase(status.trim()) && !"전체".equals(status.trim()))
                ? status.trim() : null;

        org.springframework.data.jpa.domain.Specification<com.example.ims.entity.CoaRequestLog> spec = (root, query, cb) -> {
            java.util.List<jakarta.persistence.criteria.Predicate> predicates = new java.util.ArrayList<>();
            if (cleanManufacturer != null) {
                predicates.add(cb.like(cb.lower(root.get("manufacturer")), "%" + cleanManufacturer.toLowerCase() + "%"));
            }
            if (cleanStatus != null) {
                predicates.add(cb.equal(cb.upper(root.get("status")), cleanStatus.toUpperCase()));
            }
            if (start != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("requestedAt"), start));
            }
            if (end != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("requestedAt"), end));
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };

        org.springframework.data.domain.Sort newestFirst = org.springframework.data.domain.Sort.by(
                org.springframework.data.domain.Sort.Direction.DESC, "requestedAt");
        List<com.example.ims.entity.CoaRequestLog> logs = manufacturerUser == null
                ? coaRequestLogRepository.findAll(spec,
                        org.springframework.data.domain.PageRequest.of(0, 500, newestFirst)).getContent()
                : coaRequestLogRepository.findAll(spec, newestFirst).stream()
                        .filter(l -> ManufacturerScope.owns(manufacturerUser, l.getManufacturer()))
                        .limit(500)
                        .toList();

        long total = logs.size();
        long fulfilled = logs.stream().filter(l -> "FULFILLED".equalsIgnoreCase(l.getStatus())).count();
        long reminded = logs.stream().filter(l -> "REMINDED".equalsIgnoreCase(l.getStatus())).count();
        long requested = logs.stream().filter(l -> "REQUESTED".equalsIgnoreCase(l.getStatus())).count();
        long pending = requested + reminded;

        double fulfillmentRate = total > 0 ? (double) fulfilled / total * 100.0 : 0.0;
        
        double avgLeadTime = logs.stream()
                .filter(l -> l.getLeadTimeHours() != null && l.getLeadTimeHours() > 0)
                .mapToDouble(com.example.ims.entity.CoaRequestLog::getLeadTimeHours)
                .average()
                .orElse(0.0);

        java.util.Map<String, Object> summary = new java.util.HashMap<>();
        summary.put("totalRequested", total);
        summary.put("fulfilledCount", fulfilled);
        summary.put("pendingCount", pending);
        summary.put("remindedCount", reminded);
        summary.put("fulfillmentRate", Math.round(fulfillmentRate * 10.0) / 10.0);
        summary.put("avgLeadTimeHours", Math.round(avgLeadTime * 10.0) / 10.0);

        java.util.Map<String, Object> res = new java.util.HashMap<>();
        res.put("summary", summary);
        res.put("logs", logs);
        return res;
    }

    /**
     * 미회신 COA 요청 건들에 대해 제조사별 리마인드 메일을 발송하고 리마인드 횟수를 갱신합니다.
     *
     * @param logIds         리마인드 대상 요청 로그 ID 목록
     * @param senderUsername 발송자 사용자명
     * @return 성공/실패 건수 결과 맵
     */
    @Transactional
    public java.util.Map<String, Object> sendCoaReminderEmails(List<Long> logIds, String senderUsername) {
        if (logIds == null || logIds.isEmpty()) {
            return java.util.Map.of("successCount", 0, "failureCount", 0);
        }

        List<com.example.ims.entity.CoaRequestLog> targetLogs = coaRequestLogRepository.findAllById(logIds);
        List<com.example.ims.entity.CoaRequestLog> pendingLogs = targetLogs.stream()
                .filter(l -> !"FULFILLED".equalsIgnoreCase(l.getStatus()))
                .collect(java.util.stream.Collectors.toList());

        if (pendingLogs.isEmpty()) {
            return java.util.Map.of("successCount", 0, "failureCount", 0, "message", "리마인드 대상(미회신) 건이 없습니다.");
        }

        java.util.Map<String, List<com.example.ims.entity.CoaRequestLog>> grouped = pendingLogs.stream()
                .collect(java.util.stream.Collectors.groupingBy(l -> (l.getManufacturer() != null ? l.getManufacturer() : "기타") + "___" + (l.getRecipientEmail() != null ? l.getRecipientEmail() : "")));

        int success = 0;
        int failure = 0;
        int excludedCount = 0;
        java.time.LocalDateTime now = java.time.LocalDateTime.now();

        for (java.util.Map.Entry<String, List<com.example.ims.entity.CoaRequestLog>> entry : grouped.entrySet()) {
            String[] parts = entry.getKey().split("___");
            String mfrName = parts[0];
            String email = parts.length > 1 ? parts[1] : null;
            List<com.example.ims.entity.CoaRequestLog> items = entry.getValue();

            if (email == null || email.isBlank()) {
                failure += items.size();
                continue;
            }

            List<String> recipients = recipientGuard.allowedForResend(mfrName, email);
            List<String> excluded = RecipientGuard.split(List.of(email)).stream()
                    .filter(address -> !recipients.contains(address)).toList();
            if (!excluded.isEmpty()) {
                excludedCount += excluded.size();
                recipientGuard.notifyExcluded(senderUsername, "COA 재요청 (" + mfrName + ")", excluded);
            }
            if (recipients.isEmpty()) {
                failure += items.size();
                continue;
            }

            StringBuilder html = new StringBuilder();
            html.append("<html><body style=\"font-family: 'Malgun Gothic', sans-serif; line-height: 1.6; color: #333;\">");
            html.append("<div style=\"max-width: 700px; margin: 0 auto; padding: 20px; border: 1px solid #e2e8f0; border-radius: 12px;\">");
            html.append("<h2 style=\"color: #b91c1c; border-bottom: 2px solid #f87171; padding-bottom: 10px;\">[재요청] 시험성적서(COA) 등록 리마인드 안내</h2>");
            html.append("<p>안녕하세요, <b>").append(mfrName).append("</b> 품질관리 담당자님.</p>");
            html.append("<p>기존에 요청드렸던 아래 입고 제품들의 <b>시험성적서(COA)가 아직 미등록 상태</b>입니다.</p>");
            html.append("<p style=\"color: #b91c1c; font-weight: bold;\">원활한 입고 검사 및 출하 승인을 위하여 조속히 QMS 시스템에 성적서 PDF를 등록해 주시기 바랍니다.</p>");
            
            html.append("<table style=\"width: 100%; border-collapse: collapse; margin: 20px 0; font-size: 13px;\">");
            html.append("<thead><tr style=\"background-color: #fef2f2; border-bottom: 2px solid #fca5a5;\">");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: left;\">입고번호</th>");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: left;\">품목코드</th>");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: left;\">제품명</th>");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: left;\">LOT 번호</th>");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: center;\">최초 요청일시</th>");
            html.append("<th style=\"padding: 10px; border: 1px solid #cbd5e1; text-align: center;\">리마인드 회차</th>");
            html.append("</tr></thead><tbody>");

            for (com.example.ims.entity.CoaRequestLog it : items) {
                html.append("<tr>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1;\">").append(it.getGrnNumber() != null ? it.getGrnNumber() : "-").append("</td>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1;\">").append(it.getItemCode()).append("</td>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1;\">").append(it.getProductName()).append("</td>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1;\">").append(it.getLotNumber() != null ? it.getLotNumber() : "-").append("</td>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1; text-align: center;\">").append(it.getRequestedAt() != null ? it.getRequestedAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")) : "-").append("</td>");
                html.append("<td style=\"padding: 8px; border: 1px solid #cbd5e1; text-align: center; font-weight: bold; color: #dc2626;\">").append((it.getReminderCount() != null ? it.getReminderCount() : 0) + 1).append("차</td>");
                html.append("</tr>");
            }
            html.append("</tbody></table>");
            html.append("<p>※ 본 메일은 QMS 품질관리 시스템에서 전송된 리마인드 공문입니다.</p>");
            html.append("</div></body></html>");

            try {
                for (String recipient : recipients) {
                    emailService.sendCustomEmail(recipient, "[QMS 리마인드] 시험성적서(COA) 등록 재요청 안내 (" + mfrName + ")", html.toString());
                }
                for (com.example.ims.entity.CoaRequestLog it : items) {
                    it.setStatus("REMINDED");
                    it.setReminderCount((it.getReminderCount() != null ? it.getReminderCount() : 0) + 1);
                    it.setLastRemindedAt(now);
                    coaRequestLogRepository.save(it);
                }
                success += items.size();
            } catch (Exception ex) {
                log.error("Failed to send COA reminder email to {}: {}", email, ex.getMessage());
                failure += items.size();
            }
        }

        java.util.Map<String, Object> res = new java.util.HashMap<>();
        res.put("excludedCount", excludedCount);
        res.put("successCount", success);
        res.put("failureCount", failure);
        return res;
    }

    /**
     * 입고 건의 현품표/라벨 출력에 필요한 제품 버전, LOT, 제조/유통기한 및 유통채널 목록을 조회합니다.
     *
     * @param inboundId 입고 ID
     * @return 라벨 출력용 메타데이터 맵
     */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getInboundLabelInfo(Long inboundId) {
        WmsInbound inbound = inboundRepository.findById(inboundId)
                .orElseThrow(() -> new RuntimeException("해당 입고 정보를 찾을 수 없습니다: " + inboundId));

        String itemCode = inbound.getItemCode();
        String prodName = inbound.getProductName() != null ? inbound.getProductName() : "";
        
        // 버전 정보 자동 파싱 (예: "제품명 V2", "스킨 [V6]", "세럼 (V1)" 등)
        String versionInfo = "V1";
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("(?i)(V\\d+|VER\\.?\\d+|\\[V\\d+\\]|\\(V\\d+\\))");
        java.util.regex.Matcher m = p.matcher(prodName);
        if (m.find()) {
            versionInfo = m.group(1).replace("[", "").replace("]", "").replace("(", "").replace(")", "").toUpperCase();
        }

        // 채널 목록 가져오기
        List<String> channelList = new java.util.ArrayList<>();
        if (itemCode != null && !itemCode.isBlank()) {
            productRepository.findByItemCode(itemCode).ifPresent(prod -> {
                if (prod.getChannels() != null && !prod.getChannels().isEmpty()) {
                    for (com.example.ims.entity.SalesChannel sc : prod.getChannels()) {
                        if (sc != null && sc.getName() != null && !sc.getName().isBlank()) {
                            String trimmed = sc.getName().trim();
                            if (!channelList.contains(trimmed)) {
                                channelList.add(trimmed);
                            }
                        }
                    }
                }
            });
        }
        if (channelList.isEmpty()) {
            channelList.addAll(List.of("올리브영", "다이소", "자사몰", "면세점", "수출(글로벌)", "기타"));
        }

        java.util.Map<String, Object> labelData = new java.util.HashMap<>();
        labelData.put("inboundId", inbound.getId());
        labelData.put("grnNumber", inbound.getGrnNumber());
        labelData.put("itemCode", itemCode);
        labelData.put("productName", prodName);
        labelData.put("versionInfo", versionInfo);
        labelData.put("lotNumber", inbound.getLotNumber() != null ? inbound.getLotNumber() : "");
        labelData.put("mfgDate", inbound.getMfgDate() != null ? inbound.getMfgDate() : (inbound.getInboundDate() != null ? inbound.getInboundDate().toLocalDate().toString() : ""));
        labelData.put("expirationDate", inbound.getExpirationDate() != null ? inbound.getExpirationDate() : "");
        labelData.put("manufacturer", inbound.getManufacturer() != null ? inbound.getManufacturer() : "");
        labelData.put("channels", channelList);
        labelData.put("defaultChannel", channelList.get(0));

        return labelData;
    }

    // =========================================================================
    // [Phase 1] 입고검사 부적합 통계 및 검수 난이도 차등화 (TIGHTENED / NORMAL / REDUCED)
    // =========================================================================

    private static final String LEVEL_TIGHTENED = "TIGHTENED";
    private static final String LEVEL_NORMAL = "NORMAL";
    private static final String LEVEL_REDUCED = "REDUCED";

    public static final String KEY_LOOKBACK_DAYS = "inspection.grade.lookback-days";
    public static final String KEY_TIGHTENED_DEFECT_COUNT = "inspection.grade.tightened-defect-count";
    public static final String KEY_RELEASE_CONSECUTIVE_PASS = "inspection.grade.release-consecutive-pass";
    public static final String KEY_REDUCED_CONSECUTIVE_PASS = "inspection.grade.reduced-consecutive-pass";

    private static final List<String> INSPECTION_CRITERIA_KEYS = List.of(
            KEY_LOOKBACK_DAYS,
            KEY_TIGHTENED_DEFECT_COUNT,
            KEY_RELEASE_CONSECUTIVE_PASS,
            KEY_REDUCED_CONSECUTIVE_PASS
    );

    /**
     * DB(SystemSetting) 기반 동적 검수 등급 기준 조회 (미설정 시 application.properties 기본값 폴백)
     */
    @Transactional(readOnly = true)
    public com.example.ims.dto.InspectionGradeCriteriaDto getInspectionGradeCriteria() {
        java.util.Map<String, String> dbValues = new java.util.HashMap<>();
        if (systemSettingRepository != null) {
            for (com.example.ims.entity.SystemSetting s : systemSettingRepository.findAllById(INSPECTION_CRITERIA_KEYS)) {
                dbValues.put(s.getSettingKey(), s.getSettingValue());
            }
        }
        return com.example.ims.dto.InspectionGradeCriteriaDto.builder()
                .lookbackDays(parsePositiveInt(dbValues.get(KEY_LOOKBACK_DAYS), inspectionLookbackDays))
                .tightenedDefectCount(parsePositiveInt(dbValues.get(KEY_TIGHTENED_DEFECT_COUNT), tightenedDefectCount))
                .releaseConsecutivePass(parsePositiveInt(dbValues.get(KEY_RELEASE_CONSECUTIVE_PASS), tightenedConsecutivePass))
                .reducedConsecutivePass(parsePositiveInt(dbValues.get(KEY_REDUCED_CONSECUTIVE_PASS), reducedConsecutivePass))
                .build();
    }

    /**
     * 검수 등급 기준 저장 + 논리 검증 + 캐시 무효화 + 감사 로그 기록
     */
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public com.example.ims.dto.InspectionGradeCriteriaDto updateInspectionGradeCriteria(
            com.example.ims.dto.InspectionGradeCriteriaDto dto,
            String username) {
        if (dto == null
                || dto.getLookbackDays() == null || dto.getLookbackDays() < 1
                || dto.getTightenedDefectCount() == null || dto.getTightenedDefectCount() < 1
                || dto.getReleaseConsecutivePass() == null || dto.getReleaseConsecutivePass() < 1
                || dto.getReducedConsecutivePass() == null || dto.getReducedConsecutivePass() < 1) {
            throw new IllegalArgumentException("모든 검수 등급 기준 수치는 1 이상의 정수여야 합니다.");
        }
        if (dto.getReducedConsecutivePass() < dto.getReleaseConsecutivePass()) {
            throw new IllegalArgumentException("간소화 점검 연속 적합 기준은 집중 점검 해제 기준 이상이어야 합니다.");
        }

        com.example.ims.dto.InspectionGradeCriteriaDto prev = getInspectionGradeCriteria();

        upsertSetting(KEY_LOOKBACK_DAYS, String.valueOf(dto.getLookbackDays()), "입고검사 등급 산출 이력 조회 기간(일)");
        upsertSetting(KEY_TIGHTENED_DEFECT_COUNT, String.valueOf(dto.getTightenedDefectCount()), "집중 점검 전환 기간 내 부적합 건수 기준");
        upsertSetting(KEY_RELEASE_CONSECUTIVE_PASS, String.valueOf(dto.getReleaseConsecutivePass()), "집중 점검 해제 연속 적합 횟수 기준");
        upsertSetting(KEY_REDUCED_CONSECUTIVE_PASS, String.valueOf(dto.getReducedConsecutivePass()), "간소화 점검 전환 연속 적합 횟수 기준");

        if (auditLogService != null) {
            try {
                auditLogService.logAction(
                        username != null ? username : "SYSTEM",
                        "UPDATE",
                        "검수 등급 기준 설정",
                        String.format(
                                "입고검사 등급 기준 변경: [이전] 기간=%d일, 집중부적합=%d건, 해제연속=%d회, 간소화연속=%d회 -> [변경] 기간=%d일, 집중부적합=%d건, 해제연속=%d회, 간소화연속=%d회",
                                prev.getLookbackDays(), prev.getTightenedDefectCount(), prev.getReleaseConsecutivePass(), prev.getReducedConsecutivePass(),
                                dto.getLookbackDays(), dto.getTightenedDefectCount(), dto.getReleaseConsecutivePass(), dto.getReducedConsecutivePass()
                        )
                );
            } catch (Exception e) {
                log.warn("[INSPECTION-CRITERIA] Failed to write audit log: {}", e.getMessage());
            }
        }

        return getInspectionGradeCriteria();
    }

    private void upsertSetting(String key, String value, String description) {
        if (systemSettingRepository == null) {
            return;
        }
        com.example.ims.entity.SystemSetting setting = systemSettingRepository.findById(key)
                .orElse(com.example.ims.entity.SystemSetting.builder()
                        .settingKey(key)
                        .settingValue(value)
                        .description(description)
                        .build());
        setting.setSettingValue(value);
        setting.setDescription(description);
        systemSettingRepository.save(setting);
    }

    private int parsePositiveInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(raw.trim());
            return parsed >= 1 ? parsed : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private record InspectionEvaluation(
            String level,
            long nonConformingCount,
            int consecutivePassCount,
            String recentDefectReason,
            String recentDefectDate,
            String recentDefectLot
    ) {}

    /**
     * 입고 목록에 품목별 검수 등급 및 최근 부적합 이력을 N+1 없이 배치(IN절 1회)로 주입합니다.
     */
    @Transactional(readOnly = true)
    public void enrichInboundInspectionLevels(List<WmsInbound> inbounds, String companyFilter) {
        if (inbounds == null || inbounds.isEmpty()) {
            return;
        }
        java.util.Set<String> itemCodes = inbounds.stream()
                .map(WmsInbound::getItemCode)
                .filter(c -> c != null && !c.isBlank())
                .collect(java.util.stream.Collectors.toSet());
        if (itemCodes.isEmpty()) {
            return;
        }

        String normalizedFilter = (companyFilter != null && !companyFilter.isBlank()) ? companyFilter : null;
        List<Object[]> rows = inboundRepository.findInspectionHistoryByItemCodes(itemCodes, normalizedFilter);
        java.util.Map<String, List<Object[]>> groupedByItem = new java.util.HashMap<>();
        for (Object[] row : rows) {
            String code = (String) row[0];
            if (code != null) {
                groupedByItem.computeIfAbsent(code, k -> new java.util.ArrayList<>()).add(row);
            }
        }

        com.example.ims.dto.InspectionGradeCriteriaDto criteria = getInspectionGradeCriteria();
        java.time.LocalDateTime lookbackCutoff = java.time.LocalDateTime.now().minusDays(criteria.getLookbackDays());
        java.util.Map<String, InspectionEvaluation> evalMap = new java.util.HashMap<>();
        for (String code : itemCodes) {
            evalMap.put(code, evaluateItemInspection(groupedByItem.getOrDefault(code, java.util.Collections.emptyList()), lookbackCutoff, criteria));
        }

        for (WmsInbound inbound : inbounds) {
            InspectionEvaluation eval = evalMap.get(inbound.getItemCode());
            if (eval != null) {
                inbound.setInspectionLevel(eval.level());
                inbound.setNonConformingCount(eval.nonConformingCount());
                inbound.setConsecutivePassCount(eval.consecutivePassCount());
                inbound.setRecentDefectReason(eval.recentDefectReason());
                inbound.setRecentDefectDate(eval.recentDefectDate());
            }
        }
    }

    /**
     * 단건 품목 선택 시 검수 등급 및 직전 부적합 이력 경량 조회
     */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getItemInspectionLevel(String itemCode, String companyFilter) {
        String normalizedFilter = (companyFilter != null && !companyFilter.isBlank()) ? companyFilter : null;
        List<Object[]> rows = (itemCode != null && !itemCode.isBlank())
                ? inboundRepository.findInspectionHistoryByItemCodes(List.of(itemCode), normalizedFilter)
                : java.util.Collections.emptyList();

        com.example.ims.dto.InspectionGradeCriteriaDto criteria = getInspectionGradeCriteria();
        InspectionEvaluation eval = evaluateItemInspection(rows, java.time.LocalDateTime.now().minusDays(criteria.getLookbackDays()), criteria);
        java.util.Map<String, Object> res = new java.util.LinkedHashMap<>();
        res.put("itemCode", itemCode);
        res.put("inspectionLevel", eval.level());
        res.put("nonConformingCount", eval.nonConformingCount());
        res.put("consecutivePassCount", eval.consecutivePassCount());
        res.put("recentDefectDate", eval.recentDefectDate());
        res.put("recentDefectReason", eval.recentDefectReason());
        res.put("recentDefectLot", eval.recentDefectLot());
        res.put("lookbackDays", criteria.getLookbackDays());
        res.put("tightenedDefectCount", criteria.getTightenedDefectCount());
        res.put("tightenedConsecutivePass", criteria.getReleaseConsecutivePass());
        res.put("reducedConsecutivePass", criteria.getReducedConsecutivePass());
        return res;
    }

    /**
     * 부적합 제품 통계, 제조사별 현황, 검수 등급별 요약 KPI 집계 (DB GROUP BY + 배치 이력 2회 쿼리)
     */
    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getNonConformingStats(String companyFilter) {
        String normalizedFilter = (companyFilter != null && !companyFilter.isBlank()) ? companyFilter : null;
        List<Object[]> aggregatedRows = inboundRepository.findAggregatedItemInspectionStats(normalizedFilter);
        List<Object[]> historyRows = inboundRepository.findAllInspectionHistoryForStats(normalizedFilter);

        java.util.Map<String, List<Object[]>> historyByItem = new java.util.HashMap<>();
        for (Object[] row : historyRows) {
            String code = (String) row[0];
            if (code != null) {
                historyByItem.computeIfAbsent(code, k -> new java.util.ArrayList<>()).add(row);
            }
        }

        com.example.ims.dto.InspectionGradeCriteriaDto criteria = getInspectionGradeCriteria();
        java.time.LocalDateTime lookbackCutoff = java.time.LocalDateTime.now().minusDays(criteria.getLookbackDays());

        List<java.util.Map<String, Object>> nonConformingItems = new java.util.ArrayList<>();
        java.util.Map<String, long[]> mfrCounters = new java.util.LinkedHashMap<>();
        long totalNonConformingCount = 0L;
        long tightenedItemCount = 0L;
        long reducedItemCount = 0L;

        for (Object[] agg : aggregatedRows) {
            String itemCode = (String) agg[0];
            String productName = (String) agg[1];
            String manufacturer = (String) agg[2];
            long totalCount = agg[3] != null ? ((Number) agg[3]).longValue() : 0L;
            long defectCount = agg[4] != null ? ((Number) agg[4]).longValue() : 0L;

            InspectionEvaluation eval = evaluateItemInspection(
                    historyByItem.getOrDefault(itemCode, java.util.Collections.emptyList()),
                    lookbackCutoff,
                    criteria
            );

            totalNonConformingCount += defectCount;
            if (LEVEL_TIGHTENED.equals(eval.level())) {
                tightenedItemCount++;
            } else if (LEVEL_REDUCED.equals(eval.level())) {
                reducedItemCount++;
            }

            if (manufacturer != null && !manufacturer.isBlank()) {
                long[] counts = mfrCounters.computeIfAbsent(manufacturer, k -> new long[3]);
                counts[0] += totalCount;
                counts[1] += defectCount;
                if (LEVEL_TIGHTENED.equals(eval.level())) {
                    counts[2] += 1;
                }
            }

            if (defectCount > 0) {
                double defectRate = totalCount > 0 ? Math.round((defectCount * 1000.0) / totalCount) / 10.0 : 0.0;
                java.util.Map<String, Object> itemMap = new java.util.LinkedHashMap<>();
                itemMap.put("itemCode", itemCode);
                itemMap.put("productName", productName);
                itemMap.put("manufacturer", manufacturer);
                itemMap.put("totalCount", totalCount);
                itemMap.put("nonConformingCount", defectCount);
                itemMap.put("defectRate", defectRate);
                itemMap.put("recentDefectDate", eval.recentDefectDate());
                itemMap.put("recentDefectReason", eval.recentDefectReason());
                itemMap.put("recentDefectLot", eval.recentDefectLot());
                itemMap.put("inspectionLevel", eval.level());
                itemMap.put("consecutivePassCount", eval.consecutivePassCount());
                nonConformingItems.add(itemMap);
            }
        }

        nonConformingItems.sort((a, b) -> {
            int cmp = Long.compare(((Number) b.get("nonConformingCount")).longValue(), ((Number) a.get("nonConformingCount")).longValue());
            if (cmp != 0) return cmp;
            String dB = String.valueOf(b.getOrDefault("recentDefectDate", ""));
            String dA = String.valueOf(a.getOrDefault("recentDefectDate", ""));
            return dB.compareTo(dA);
        });

        List<java.util.Map<String, Object>> manufacturerStats = new java.util.ArrayList<>();
        for (java.util.Map.Entry<String, long[]> entry : mfrCounters.entrySet()) {
            long total = entry.getValue()[0];
            long defects = entry.getValue()[1];
            long tightened = entry.getValue()[2];
            if (defects > 0 || tightened > 0) {
                double rate = total > 0 ? Math.round((defects * 1000.0) / total) / 10.0 : 0.0;
                java.util.Map<String, Object> mMap = new java.util.LinkedHashMap<>();
                mMap.put("manufacturer", entry.getKey());
                mMap.put("totalCount", total);
                mMap.put("nonConformingCount", defects);
                mMap.put("defectRate", rate);
                mMap.put("tightenedItemCount", tightened);
                manufacturerStats.add(mMap);
            }
        }
        manufacturerStats.sort((a, b) -> Long.compare(((Number) b.get("nonConformingCount")).longValue(), ((Number) a.get("nonConformingCount")).longValue()));

        java.util.Map<String, Object> summary = new java.util.LinkedHashMap<>();
        summary.put("totalNonConformingCount", totalNonConformingCount);
        summary.put("nonConformingItemCount", nonConformingItems.size());
        summary.put("tightenedItemCount", tightenedItemCount);
        summary.put("reducedItemCount", reducedItemCount);
        summary.put("totalInspectedItemCount", aggregatedRows.size());
        summary.put("lookbackDays", criteria.getLookbackDays());
        summary.put("tightenedDefectCount", criteria.getTightenedDefectCount());
        summary.put("tightenedConsecutivePass", criteria.getReleaseConsecutivePass());
        summary.put("reducedConsecutivePass", criteria.getReducedConsecutivePass());

        java.util.Map<String, Object> response = new java.util.LinkedHashMap<>();
        response.put("summary", summary);
        response.put("items", nonConformingItems);
        response.put("manufacturers", manufacturerStats);
        return response;
    }

    private InspectionEvaluation evaluateItemInspection(
            List<Object[]> rows,
            java.time.LocalDateTime lookbackCutoff,
            com.example.ims.dto.InspectionGradeCriteriaDto criteria) {
        long defectCount = 0L;
        long defectCountInLookback = 0L;
        int consecutivePass = 0;
        boolean streakBroken = false;
        String recentDefectReason = null;
        String recentDefectDate = null;
        String recentDefectLot = null;

        for (Object[] row : rows) {
            java.time.LocalDateTime inboundDate = (java.time.LocalDateTime) row[1];
            String status = (String) row[2];
            String inboundResult = (String) row[3];
            String finalResult = (String) row[4];

            boolean isNonConforming = "부적합".equals(inboundResult) || "부적합".equals(finalResult) || "반품".equals(status);
            boolean isPassing = !isNonConforming && ("적합".equals(inboundResult) || "적합".equals(finalResult));

            if (isNonConforming) {
                defectCount++;
                streakBroken = true;
                if (inboundDate != null && !inboundDate.isBefore(lookbackCutoff)) {
                    defectCountInLookback++;
                }
                if (recentDefectDate == null) {
                    recentDefectDate = inboundDate != null ? inboundDate.toLocalDate().toString() : "-";
                    recentDefectLot = (String) row[9];
                    recentDefectReason = firstNonBlank(
                            (String) row[6], // finalInspectionRemarks
                            (String) row[5], // remark
                            (String) row[7], // controlSampleRemarks
                            (String) row[8], // mfrRemarks
                            "반품".equals(status) ? "입고 반품 처리" : "부적합 판정"
                    );
                }
            } else if (isPassing && !streakBroken) {
                consecutivePass++;
            }
        }

        String level;
        if (defectCountInLookback >= criteria.getTightenedDefectCount()
                || (defectCount > 0 && consecutivePass < criteria.getReleaseConsecutivePass())) {
            level = LEVEL_TIGHTENED;
        } else if (defectCount == 0 && consecutivePass >= criteria.getReducedConsecutivePass()) {
            level = LEVEL_REDUCED;
        } else {
            level = LEVEL_NORMAL;
        }

        return new InspectionEvaluation(level, defectCount, consecutivePass, recentDefectReason, recentDefectDate, recentDefectLot);
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return "부적합 판정";
    }
}
