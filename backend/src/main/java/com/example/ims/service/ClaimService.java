package com.example.ims.service;

import com.example.ims.dto.ClaimDashboardDto;
import org.springframework.transaction.annotation.Transactional;
import com.example.ims.entity.Claim;
import com.example.ims.entity.Product;
import com.example.ims.repository.ClaimRepository;
import com.example.ims.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import com.example.ims.entity.ClaimHistory;
import com.example.ims.repository.ClaimHistoryRepository;
import com.example.ims.entity.User;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 고객 클레임(Claim) 접수, 조회, 수정, 제조사 공유, 대시보드 통계 및 엑셀 추출을 담당하는 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 클레임 전 수명주기(접수 → 원인분석 → 대책수립 → 종결)와 본사/제조사 간 협업 워크플로우,
 * 필드별 변경 이력 추적, 이메일 통보 및 통계 집계를 제공합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>역할 기반({@code ROLE_MANUFACTURER} 수평 격리 및 품질팀 분석 내역 마스킹) 클레임 검색/페이징</li>
 *   <li>클레임 등록({@code CLM-YYYYMMDD-NNN} 시퀀스 채번)·수정(낙관적 락 검증 및 필드별 이력 배치 저장)·소프트 삭제</li>
 *   <li>제조사 대책서 제출 감지, 크리티컬 클레임 대책 재요청 및 이메일 발송/이력 기록</li>
 *   <li>대시보드 통계 캐싱({@code dashboard_stats}) 및 엑셀 내보내기</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>XSS 새니타이징({@code XssSanitizer}) 및 제조사 계정의 본사 전용 필드 변조 차단</li>
 *   <li>{@code ThreadLocal<List<ClaimHistory>>}를 이용한 단일 트랜잭션 내 변경 이력 배치 저장</li>
 *   <li>저장/수정/삭제 시 {@code @CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)} 적용</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link ClaimRepository}, {@link ClaimHistoryRepository}, {@link ProductRepository},
 * {@link EmailService}, {@link MailDispatchHistoryService}, {@link ExcelExportService}</p>
 */
@Service
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class ClaimService {

    private final RecipientGuard recipientGuard;
    private final ClaimRepository claimRepository;
    private final ProductRepository productRepository;
    private final ClaimHistoryRepository claimHistoryRepository;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final AuditLogService auditLogService;
    private final FileStorageService fileStorageService;
    private final ExcelExportService excelExportService;
    private final com.example.ims.repository.UserRepository userRepository;
    private final EmailService emailService;
    private final com.example.ims.repository.ManufacturerRepository manufacturerRepository;
    private final MailTemplateService mailTemplateService;
    private final MailDispatchHistoryService mailDispatchHistoryService;

    /**
     * 사용자 역할과 소속 회사에 따라 접근 가능한 클레임 목록을 조회합니다.
     *
     * @param role        사용자 역할 문자열
     * @param companyName 사용자 소속 회사명
     * @return 클레임 엔티티 목록
     */
    @Transactional(readOnly = true)
    public List<Claim> getClaims(String role, String companyName) {
        List<Claim> claims;
        if (role != null && role.contains("MANUFACTURER")) {
            claims = claimRepository.findByManufacturerAndSharedWithManufacturerTrue(
                    ManufacturerScope.filterName(cleanCompanyName(companyName)));
        } else {
            claims = claimRepository.findAll();
        }
        return claims;
    }

    @Transactional(readOnly = true)
    public long countTotalClaims() {
        return claimRepository.count();
    }

    @Transactional(readOnly = true)
    public long countSharedClaims() {
        return claimRepository.countBySharedWithManufacturerTrue();
    }

    @Transactional(readOnly = true)
    public List<Claim> searchClaims(String role, String companyName, String startDate, String endDate, String itemCode,
            String productName, String lotNumber, String country, String qualityStatus, String claimNumber,
            String manufacturer, String sharedFilterStr, Boolean isCriticalClaim) {
        return searchClaims(role, companyName, startDate, endDate, itemCode, productName, lotNumber, country,
                qualityStatus, claimNumber, manufacturer, sharedFilterStr, isCriticalClaim, null);
    }

    /**
     * 다중 조건으로 클레임 목록을 검색합니다. 제조사 계정인 경우 품질팀 내부 분석 필드를 마스킹합니다.
     *
     * @param role                사용자 역할
     * @param companyName         소속 회사명
     * @param startDate           접수 시작일
     * @param endDate             접수 종료일
     * @param itemCode            품목코드
     * @param productName         제품명
     * @param lotNumber           LOT 번호
     * @param country             국가
     * @param qualityStatus       품질 상태
     * @param claimNumber         클레임 번호
     * @param manufacturer        제조사명
     * @param sharedFilterStr     제조사 공유 여부 필터
     * @param isCriticalClaim     크리티컬 클레임 여부
     * @param consumerReplyNeeded 고객 회신 필요 여부
     * @return 검색된 클레임 목록
     */
    @Transactional(readOnly = true)
    public List<Claim> searchClaims(String role, String companyName, String startDate, String endDate, String itemCode,
            String productName, String lotNumber, String country, String qualityStatus, String claimNumber,
            String manufacturer, String sharedFilterStr, Boolean isCriticalClaim, String consumerReplyNeeded) {
        Specification<Claim> spec = buildClaimSpecification(
            role, companyName, startDate, endDate, itemCode,
            productName, lotNumber, country, qualityStatus, claimNumber,
            manufacturer, sharedFilterStr, isCriticalClaim, consumerReplyNeeded
        );

        try {
            List<Claim> results = claimRepository.findAll(spec);

            // [추가] 제조사 권한일 경우 품질팀의 분석 내역 마스킹 (Security)
            if (role != null && (role.equals("ROLE_MANUFACTURER") || role.equals("MANUFACTURER"))) {
                for (Claim c : results) {
                    c.setRootCauseAnalysis(null);
                    c.setPreventativeAction(null);
                }
            }
            log.debug("Found {} claims for search criteria", results.size());
            return results;
        } catch (Exception e) {
            log.error("CRITICAL ERROR in claimRepository.findAll(spec): {}", e.getMessage(), e);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<Claim> searchClaimsPaged(String role, String companyName, String startDate, String endDate, String itemCode,
            String productName, String lotNumber, String country, String qualityStatus, String claimNumber,
            String manufacturer, String sharedFilterStr, Boolean isCriticalClaim, org.springframework.data.domain.Pageable pageable) {
        return searchClaimsPaged(role, companyName, startDate, endDate, itemCode, productName, lotNumber, country,
                qualityStatus, claimNumber, manufacturer, sharedFilterStr, isCriticalClaim, null, pageable);
    }

    /**
     * 다중 조건으로 클레임 목록을 페이징 검색합니다.
     *
     * @param role                사용자 역할
     * @param companyName         소속 회사명
     * @param startDate           접수 시작일
     * @param endDate             접수 종료일
     * @param itemCode            품목코드
     * @param productName         제품명
     * @param lotNumber           LOT 번호
     * @param country             국가
     * @param qualityStatus       품질 상태
     * @param claimNumber         클레임 번호
     * @param manufacturer        제조사명
     * @param sharedFilterStr     제조사 공유 여부 필터
     * @param isCriticalClaim     크리티컬 클레임 여부
     * @param consumerReplyNeeded 고객 회신 필요 여부
     * @param pageable            페이징 정보
     * @return 페이징된 클레임 목록
     */
    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<Claim> searchClaimsPaged(String role, String companyName, String startDate, String endDate, String itemCode,
            String productName, String lotNumber, String country, String qualityStatus, String claimNumber,
            String manufacturer, String sharedFilterStr, Boolean isCriticalClaim, String consumerReplyNeeded,
            org.springframework.data.domain.Pageable pageable) {
        Specification<Claim> spec = buildClaimSpecification(
            role, companyName, startDate, endDate, itemCode,
            productName, lotNumber, country, qualityStatus, claimNumber,
            manufacturer, sharedFilterStr, isCriticalClaim, consumerReplyNeeded
        );

        try {
            org.springframework.data.domain.Page<Claim> results = claimRepository.findAll(spec, pageable);

            // [추가] 제조사 권한일 경우 품질팀의 분석 내역 마스킹 (Security)
            if (role != null && (role.equals("ROLE_MANUFACTURER") || role.equals("MANUFACTURER"))) {
                results.getContent().forEach(c -> {
                    c.setRootCauseAnalysis(null);
                    c.setPreventativeAction(null);
                });
            }
            return results;
        } catch (Exception e) {
            log.error("CRITICAL ERROR in claimRepository.findAll(spec, pageable): {}", e.getMessage(), e);
            throw e;
        }
    }

    private Specification<Claim> buildClaimSpecification(String role, String companyName, String startDate, String endDate, String itemCode,
            String productName, String lotNumber, String country, String qualityStatus, String claimNumber,
            String manufacturer, String sharedFilterStr, Boolean isCriticalClaim) {
        return buildClaimSpecification(role, companyName, startDate, endDate, itemCode, productName, lotNumber,
                country, qualityStatus, claimNumber, manufacturer, sharedFilterStr, isCriticalClaim, null);
    }

    private Specification<Claim> buildClaimSpecification(String role, String companyName, String startDate, String endDate, String itemCode,
            String productName, String lotNumber, String country, String qualityStatus, String claimNumber,
            String manufacturer, String sharedFilterStr, Boolean isCriticalClaim, String consumerReplyNeeded) {
        Boolean sharedWithManufacturer = null;
        if (sharedFilterStr != null && !sharedFilterStr.trim().isEmpty()) {
            if (sharedFilterStr.equalsIgnoreCase("true") || sharedFilterStr.equals("1")) {
                sharedWithManufacturer = true;
            } else if (sharedFilterStr.equalsIgnoreCase("false") || sharedFilterStr.equals("0")) {
                sharedWithManufacturer = false;
            }
        }

        final Boolean finalSharedValue = sharedWithManufacturer;

        return (root, query, cb) -> {
            try {
                List<Predicate> predicates = new ArrayList<>();

                // 1. [권한 필터] 제조사 권한은 오로지 본인 회사의 '공유된' 항목만 접근 가능
                if (role != null && (role.equals("ROLE_MANUFACTURER") || role.equals("MANUFACTURER"))) {
                    String company = cleanCompanyName(companyName);
                    predicates.add(company.isEmpty() ? cb.disjunction() : cb.equal(root.get("manufacturer"), company));
                    predicates.add(cb.isTrue(root.get("sharedWithManufacturer")));
                }

                // 2. [날짜 필터]
                if (startDate != null && !startDate.trim().isEmpty() && endDate != null && !endDate.trim().isEmpty()) {
                    try {
                        predicates.add(cb.between(root.get("receiptDate"), LocalDate.parse(startDate),
                                LocalDate.parse(endDate)));
                    } catch (Exception e) {
                        log.warn("Date parse error: {} ~ {}", startDate, endDate);
                    }
                }

                // 3. [일반 검색 조건]
                if (itemCode != null && !itemCode.trim().isEmpty())
                    predicates.add(cb.like(cb.lower(root.get("itemCode")), "%" + itemCode.trim().toLowerCase() + "%"));
                if (productName != null && !productName.trim().isEmpty())
                    predicates.add(
                            cb.like(cb.lower(root.get("productName")), "%" + productName.trim().toLowerCase() + "%"));
                if (lotNumber != null && !lotNumber.trim().isEmpty())
                    predicates
                            .add(cb.like(cb.lower(root.get("lotNumber")), "%" + lotNumber.trim().toLowerCase() + "%"));
                if (country != null && !country.trim().isEmpty())
                    predicates.add(cb.like(cb.lower(root.get("country")), "%" + country.trim().toLowerCase() + "%"));

                if (qualityStatus != null && !qualityStatus.trim().isEmpty()) {
                    predicates.add(cb.equal(root.get("qualityStatus"), qualityStatus.trim()));
                }

                if (claimNumber != null && !claimNumber.trim().isEmpty()) {
                    predicates.add(cb.like(root.get("claimNumber"), "%" + claimNumber.trim() + "%"));
                }

                if (manufacturer != null && !manufacturer.trim().isEmpty()) {
                    predicates.add(cb.like(cb.lower(root.get("manufacturer")), "%" + manufacturer.trim().toLowerCase() + "%"));
                }

                // 4. [제조사 공유 여부 필터]
                if (finalSharedValue != null) {
                    predicates.add(cb.equal(root.get("sharedWithManufacturer"), finalSharedValue));
                }

                // 5. [크리티컬 클레임 필터]
                if (isCriticalClaim != null) {
                    predicates.add(cb.equal(root.get("isCriticalClaim"), isCriticalClaim));
                }

                // 6. [고객 회신 필요 필터]
                if (consumerReplyNeeded != null && !consumerReplyNeeded.trim().isEmpty()) {
                    predicates.add(cb.equal(root.get("consumerReplyNeeded"), consumerReplyNeeded.trim()));
                }

                query.orderBy(cb.desc(root.get("receiptDate")));
                return cb.and(predicates.toArray(new Predicate[0]));
            } catch (Exception e) {
                log.error("CRITICAL ERROR inside Specification lambda: {}", e.getMessage(), e);
                throw e;
            }
        };
    }

    private void sanitizeClaimFields(Claim claim) {
        if (claim == null) return;
        claim.setClaimContent(com.example.ims.util.XssSanitizer.sanitize(claim.getClaimContent()));
        claim.setRootCauseAnalysis(com.example.ims.util.XssSanitizer.sanitize(claim.getRootCauseAnalysis()));
        claim.setPreventativeAction(com.example.ims.util.XssSanitizer.sanitize(claim.getPreventativeAction()));
        claim.setMfrRootCauseAnalysis(com.example.ims.util.XssSanitizer.sanitize(claim.getMfrRootCauseAnalysis()));
        claim.setMfrPreventativeAction(com.example.ims.util.XssSanitizer.sanitize(claim.getMfrPreventativeAction()));
        claim.setMfrRemarks(com.example.ims.util.XssSanitizer.sanitize(claim.getMfrRemarks()));
    }

    /**
     * 신규 클레임을 등록하거나 기본 정보를 저장하고, 제조사 공유 시 알림 및 감사 이벤트를 발행합니다.
     *
     * @param claim 저장할 클레임 엔티티
     * @return 저장된 클레임 엔티티
     */
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public Claim saveClaim(Claim claim) {
        sanitizeClaimFields(claim);
        if (claim.getReceiptDate() == null) {
            claim.setReceiptDate(LocalDate.now());
        }

        // [Task 4] PostgreSQL 시퀀스 기반 채번 (CLM-YYYYMMDD-NNN) - 3자리 0패딩 적용
        if (claim.getClaimNumber() == null || claim.getClaimNumber().isEmpty()) {
            String dateStr = claim.getReceiptDate().toString().replace("-", "");
            Long seq = claimRepository.getNextClaimSequence();
            String newNumber = String.format("CLM-%s-%03d", dateStr, seq);
            claim.setClaimNumber(newNumber);
        }

        // [방어적 코딩] 기초 유효성 검증
        if (claim.getProductName() == null || claim.getProductName().trim().isEmpty()) {
            throw new RuntimeException("Product Name is mandatory.");
        }

        boolean isNew = claim.getId() == null;
        // 기존 건의 상태는 updateClaim 에서만 다시 판정한다(직접 고른 상태 유지).
        if (isNew) {
            determineStatus(claim);
            claim.setMfrStatus("1. 접수");
        }
        Claim saved = claimRepository.save(claim);

        // [알림 연동] 신규 클레임이 등록되고 제조사 공유 상태일 때, 비동기 이벤트 발행
        if (isNew && saved.isSharedWithManufacturer() && saved.getManufacturer() != null) {
            eventPublisher.publishEvent(com.example.ims.event.NotificationEvent.builder()
                .eventType("NEW_CLAIM_SHARE")
                .sourceDomain("CLAIM")
                .sourceAction("CREATE")
                .title("신규 클레임 접수 알림")
                .message(String.format("품목 %s(Lot: %s)에 대한 신규 클레임(%s)이 접수되었습니다. 확인 부탁드립니다.", 
                    saved.getProductName(), saved.getLotNumber() != null ? saved.getLotNumber() : "-", saved.getClaimNumber()))
                .category("CLAIM")
                .companyName(saved.getManufacturer())
                .linkUrl(String.format("/claims?claimId=%d", saved.getId()))
                .build());
        }

        // [고도화] 직접 호출 대신 이벤트를 발행하여 AuditLogService와 결합도 해제
        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("CLAIM")
                .entityId(saved.getId())
                .action(isNew ? "CREATE" : "UPDATE")
                .modifier("\uC2DC\uC2A4\uD15C/\uD488\uC9C8\uD300")
                .description((isNew ? "\uC2E0\uCD5C \uD074\uB608\uC784 \uC811\uC218: "
                        : "\uD074\uB608\uC784 \uC815\uBCF4 \uAC31\uC2E0: ") + saved.getClaimNumber())
                .newEntity(saved)
                .build());

        return saved;
    }

    /**
     * 클레임을 소프트 삭제하고 감사 이벤트를 발행합니다.
     *
     * @param id   클레임 ID
     * @param user 삭제 요청 사용자
     */
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public void deleteClaim(Long id, User user) {
        Claim claim = getClaim(id, user, false);
        String oldJson = captureJson(claim);
        claim.setDeleted(true); // Soft delete
        claim.setDeletedAt(java.time.LocalDateTime.now());
        Claim saved = claimRepository.save(claim);

        String company = user.getCompanyName() != null ? user.getCompanyName() : "시스템";
        String modifierName = user.getName() + " (" + company + ")";

        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("CLAIM")
                .entityId(id)
                .action("DELETE")
                .modifier(modifierName)
                .description("클레임 삭제: " + saved.getClaimNumber())
                .oldEntity(oldJson)
                .newEntity(saved)
                .build());
    }

    /**
     * 보조 헬퍼: 현재 엔티티 상태를 감사 로그용 JSON으로 수동 변환 (이벤트 발행 전 시점 스냅샷)
     */
    private String captureJson(Claim claim) {
        // [수정] AuditLogService 직접 호출 대신 정적 변환기나 다른 방식 고려 가능하나
        // 여기서는 필드별 비교 로직이 이미 있으므로 최소한으로 유지
        return "SNAPSHOT_" + claim.getClaimNumber();
    }

    // [고도화 2] 데이터 상태에 따른 5단계 자동 상태 판정 (최고 단계 기준, 역전이 지원)
    private void determineStatus(Claim claim) {
        com.example.ims.entity.ClaimStatus status = com.example.ims.entity.ClaimStatus.RECEIPT;

        if (claim.getTerminationDate() != null) {
            status = com.example.ims.entity.ClaimStatus.TERMINATED;
        } else if (claim.getPreventativeAction() != null && !claim.getPreventativeAction().isEmpty()) {
            status = com.example.ims.entity.ClaimStatus.PREVENTATIVE;
        } else if (claim.getRootCauseAnalysis() != null && !claim.getRootCauseAnalysis().isEmpty()) {
            status = com.example.ims.entity.ClaimStatus.ROOT_CAUSE;
        } else if ("수령".equals(claim.getQualityReceivedReturnedProduct()) && claim.getQualityReceivedDate() != null) {
            status = com.example.ims.entity.ClaimStatus.CLAIM_RECEIPT;
        }

        claim.setQualityStatus(status.getValue());
    }

    private static final String LEGACY_DEFAULT_STATUS = "0단계 (접수 대기)";
    private static final java.util.Set<String> QUALITY_STATUSES = java.util.Arrays
            .stream(com.example.ims.entity.ClaimStatus.values())
            .map(com.example.ims.entity.ClaimStatus::getValue)
            .collect(java.util.stream.Collectors.toSet());
    private static final java.util.Set<String> MFR_STATUSES =
            java.util.Set.of("1. 접수", "2. 원인분석", "3. 대책수립", "4. 클레임 종결", "대책 재요청");

    /** 품질 상태를 정하는 항목들. 값이 달라지면 다시 판정한다. */
    private static List<Object> qualityStageInputs(Claim c) {
        return java.util.Arrays.asList(c.getTerminationDate(), text(c.getPreventativeAction()), text(c.getRootCauseAnalysis()),
                "수령".equals(c.getQualityReceivedReturnedProduct()), c.getQualityReceivedDate());
    }

    private static List<Object> mfrStageInputs(Claim c) {
        return java.util.Arrays.asList(c.getMfrTerminationDate(), text(c.getMfrPreventativeAction()),
                text(c.getMfrRootCauseAnalysis()), "회수".equals(c.getMfrRecallStatus()), c.getMfrRecallDate());
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    /**
     * 사용자가 직접 바꾼 상태면 그 값을, 아니면 null 을 돌려준다.
     * 상태를 생략한 요청에는 엔티티 기본값이 들어오므로 그 값은 "안 보냄"으로 본다.
     */
    private static String chosenStatus(String requested, String stored, java.util.Set<String> allowed) {
        if (requested == null || requested.isBlank() || requested.equals(stored) || LEGACY_DEFAULT_STATUS.equals(requested)) {
            return null;
        }
        if (!allowed.contains(requested)) {
            throw new IllegalArgumentException("알 수 없는 클레임 상태입니다: " + requested);
        }
        return requested;
    }

    private static String requireCancelReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("종결을 취소하려면 사유를 입력해야 합니다.");
        }
        return com.example.ims.util.XssSanitizer.sanitize(reason.trim());
    }

    // [수정] 제조사 4단계 자동 상태 판정 (1.접수, 2.원인분석, 3.대책수립, 4.종결)
    private void determineMfrStatus(Claim claim) {
        String mfrStatus = "1. 접수"; // 기본 단계

        if (claim.getMfrTerminationDate() != null) {
            mfrStatus = "4. 클레임 종결";
        } else if (claim.getMfrPreventativeAction() != null && !claim.getMfrPreventativeAction().isEmpty()) {
            mfrStatus = "3. 대책수립";
        } else if ((claim.getMfrRootCauseAnalysis() != null && !claim.getMfrRootCauseAnalysis().isEmpty())) {
            mfrStatus = "2. 원인분석";
        } else if (claim.getMfrRecallDate() != null || "회수".equals(claim.getMfrRecallStatus())) {
            mfrStatus = "1. 접수";
        }

        claim.setMfrStatus(mfrStatus);
    }

    /**
     * 화면에 돌려줄 클레임. 제조사 계정에는 목록과 같이 품질팀 분석 항목을 비워 준다.
     * 저장된 자료가 바뀌지 않도록 복사본에서 비운다.
     */
    public Claim forViewer(Claim claim, User user) {
        if (!ManufacturerScope.isManufacturer(user)) {
            return claim;
        }
        Claim view = new Claim();
        org.springframework.beans.BeanUtils.copyProperties(claim, view);
        view.setRootCauseAnalysis(null);
        view.setPreventativeAction(null);
        return view;
    }

    /**
     * 클레임 단건을 조회합니다. 제조사 사용자의 경우 소속 회사 일치 및 공유 여부를 검증합니다.
     *
     * @param id        클레임 ID
     * @param user      조회 요청 사용자
     * @param fromEmail 기존 메일 링크 호환용 (사용하지 않음)
     * @return 조회된 클레임 엔티티
     */
    @Transactional
    public Claim getClaim(Long id, User user, boolean fromEmail) {
        Claim claim = claimRepository.findById(id).orElse(null);

        boolean isManufacturer = ManufacturerScope.isManufacturer(user);
        // 제조사에게 자사 건이 아닌 것은 없는 건과 같게 응답한다.
        if (isManufacturer) {
            if (claim == null || !ManufacturerScope.owns(user, claim.getManufacturer())) {
                throw new jakarta.persistence.EntityNotFoundException("Claim not found");
            }
        }
        if (claim == null) {
            throw new jakarta.persistence.EntityNotFoundException("Claim not found with id: " + id);
        }
        if (isManufacturer) {
            if (!claim.isSharedWithManufacturer()) {
                throw new org.springframework.security.access.AccessDeniedException("해당 클레임에 대한 접근 권한이 없습니다.");
            }
        }

        org.hibernate.Hibernate.initialize(claim.getClaimPhotos());
        return claim;
    }

    @Transactional(readOnly = true)
    public List<ClaimHistory> getClaimHistory(Long claimId) {
        return claimHistoryRepository.findByClaimIdOrderByModifiedAtDesc(claimId, org.springframework.data.domain.PageRequest.of(0, 100));
    }

    private static final ThreadLocal<List<ClaimHistory>> CLAIM_HISTORY_BATCH = new ThreadLocal<>();

    private void compareAndSave(Long claimId, User user, String field, String oldVal, String newVal) {
        // [보정] null과 ""를 동일하게 취급하여 불필요한 이력 방지 및 데이터 누락 방지 통합
        String nOld = (oldVal == null || oldVal.trim().isEmpty()) ? "" : oldVal.trim();
        String nNew = (newVal == null || newVal.trim().isEmpty()) ? "" : newVal.trim();

        if (!nOld.equals(nNew)) {
            String company = user.getCompanyName() != null ? user.getCompanyName() : "시스템";
            String modifierName = user.getName() + " (" + company + ")";
            ClaimHistory history = ClaimHistory.builder()
                    .claimId(claimId)
                    .modifier(modifierName)
                    .modifierId(user.getId())
                    .modifierUsername(user.getUsername())
                    .modifierName(user.getName())
                    .modifierCompany(user.getCompanyName())
                    .fieldName(field)
                    .oldValue(nOld)
                    .newValue(nNew)
                    .build();

            List<ClaimHistory> batch = CLAIM_HISTORY_BATCH.get();
            if (batch != null) {
                batch.add(history);
            } else {
                claimHistoryRepository.save(history);
            }
        }
    }

    private String getListString(List<String> list) {
        if (list == null || list.isEmpty())
            return "[]";
        return "[" + String.join(", ", list) + "]";
    }

    /**
     * 클레임 정보를 수정하고 낙관적 락 검증, 필드별 변경 이력 배치 저장, 파일 정리 및 알림을 처리합니다.
     *
     * @param id          클레임 ID
     * @param updatedData 수정할 클레임 데이터
     * @param user        수정 요청 사용자
     * @return 수정된 클레임 엔티티
     */
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(value = {"dashboard", "dashboard_stats"}, allEntries = true)
    public Claim updateClaim(Long id, Claim updatedData, User user) {
        CLAIM_HISTORY_BATCH.set(new ArrayList<>());
        try {
            return doUpdateClaim(id, updatedData, user);
        } finally {
            CLAIM_HISTORY_BATCH.remove();
        }
    }

    /** 제조사는 아래 항목만 바꿀 수 있다. 나머지는 저장된 값을 그대로 둔다. */
    private Claim manufacturerClaimChanges(Claim existing, Claim requested) {
        Claim changes = new Claim();
        org.springframework.beans.BeanUtils.copyProperties(existing, changes);
        changes.setClaimPhotos(null);
        changes.setVersion(requested.getVersion());
        changes.setMfrStatus(requested.getMfrStatus());
        changes.setMfrRootCauseAnalysis(requested.getMfrRootCauseAnalysis());
        changes.setMfrPreventativeAction(requested.getMfrPreventativeAction());
        changes.setMfrRecallStatus(requested.getMfrRecallStatus());
        changes.setMfrRecallDate(requested.getMfrRecallDate());
        changes.setClearedDates(isCleared(requested, "mfrRecallDate") ? List.of("mfrRecallDate") : null);
        changes.setMfrTerminationDate(requested.getMfrTerminationDate());
        changes.setMfrRemarks(requested.getMfrRemarks());
        changes.setCancelMfrTermination(requested.isCancelMfrTermination());
        changes.setMfrTerminationCancelReason(requested.getMfrTerminationCancelReason());
        // 답변 PDF 경로는 upload-response 로만 바꾼다. 여기서는 비우기만 허용한다.
        if ("".equals(requested.getManufacturerResponsePdf())) {
            changes.setManufacturerResponsePdf("");
        }
        return changes;
    }

    private static boolean isCleared(Claim requested, String field) {
        return requested.getClearedDates() != null && requested.getClearedDates().contains(field);
    }

    /** 화면에서 비운 날짜를 지우고 이력에 남긴다. 종결일은 종결 취소로만 지운다. */
    private void clearDate(Long id, User user, Claim requested, String field, java.time.LocalDate stored,
            java.util.function.Consumer<java.time.LocalDate> setter) {
        if (stored == null || !isCleared(requested, field)) {
            return;
        }
        compareAndSave(id, user, Character.toUpperCase(field.charAt(0)) + field.substring(1), stored.toString(), null);
        setter.accept(null);
    }

    private Claim doUpdateClaim(Long id, Claim updatedData, User user) {
        Claim existing = getClaim(id, user, false);
        sanitizeClaimFields(updatedData);
        
        // [보안] 제조사 권한인 경우 본사 전용 관리 필드 수정 차단
        boolean isManufacturer = ManufacturerScope.isManufacturer(user);
        if (isManufacturer) {
            if (!ManufacturerScope.owns(user, existing.getManufacturer())) {
                throw new RuntimeException("귀사(협력사)에 할당되지 않은 클레임은 수정할 수 없습니다.");
            }
            updatedData = manufacturerClaimChanges(existing, updatedData);
        }
        
        // 제조사 기입 내용 수정 변경 여부 체크
        boolean mfrFieldsChanged = false;
        if (updatedData.getMfrRootCauseAnalysis() != null && !updatedData.getMfrRootCauseAnalysis().equals(existing.getMfrRootCauseAnalysis())) {
            mfrFieldsChanged = true;
        }
        if (updatedData.getMfrPreventativeAction() != null && !updatedData.getMfrPreventativeAction().equals(existing.getMfrPreventativeAction())) {
            mfrFieldsChanged = true;
        }
        // 낙관적 락 수동 검증: 요청 버전과 DB의 최신 버전 비교 (null 안전 비교)
        Long reqVersion = updatedData.getVersion() != null ? updatedData.getVersion() : 0L;
        Long dbVersion = existing.getVersion() != null ? existing.getVersion() : 0L;
        if (!reqVersion.equals(dbVersion)) {
            throw new org.springframework.orm.ObjectOptimisticLockingFailureException(Claim.class, id);
        }

        String oldJson = auditLogService.toCompactJson(existing);
        List<Object> qualityBefore = qualityStageInputs(existing);
        List<Object> mfrBefore = mfrStageInputs(existing);
        String chosenQuality = chosenStatus(updatedData.getQualityStatus(), existing.getQualityStatus(), QUALITY_STATUSES);
        String chosenMfr = chosenStatus(updatedData.getMfrStatus(), existing.getMfrStatus(), MFR_STATUSES);

        String company = user.getCompanyName() != null ? user.getCompanyName() : "시스템";
        String modifierName = user.getName() + " (" + company + ")";

        // [고도화 3] 공유 토글 필드 업데이트
        if (updatedData.isSharedWithManufacturer() != existing.isSharedWithManufacturer()) {
            compareAndSave(id, user, "SharedWithManufacturer",
                    String.valueOf(existing.isSharedWithManufacturer()),
                    String.valueOf(updatedData.isSharedWithManufacturer()));
            existing.setSharedWithManufacturer(updatedData.isSharedWithManufacturer());

            // 공유 처리 시 제조사 이메일 발송 및 시스템 알림 등록
            if (updatedData.isSharedWithManufacturer() && existing.getManufacturer() != null) {
                com.example.ims.entity.Manufacturer mfr = manufacturerRepository.findByName(existing.getManufacturer()).orElse(null);
                if (mfr != null && mfr.getEmail() != null && !mfr.getEmail().isEmpty()) {
                    emailService.sendClaimNotificationEmail(mfr.getEmail(), existing);
                } else {
                    log.warn("Cannot send claim notification email: Manufacturer email not found for {}", existing.getManufacturer());
                }
                
                eventPublisher.publishEvent(com.example.ims.event.NotificationEvent.builder()
                    .eventType("NEW_CLAIM_SHARE")
                    .sourceDomain("CLAIM")
                    .sourceAction("CREATE")
                    .title("신규 클레임 접수 알림")
                    .message(String.format("품목 %s(Lot: %s)에 대한 신규 클레임(%s)이 공유되었습니다. 확인 부탁드립니다.", 
                        existing.getProductName(), existing.getLotNumber() != null ? existing.getLotNumber() : "-", existing.getClaimNumber()))
                    .category("CLAIM")
                    .companyName(existing.getManufacturer())
                    .linkUrl(String.format("/claims?claimId=%d", existing.getId()))
                    .build());
            }
        }

        // 종결일 업데이트
        if (updatedData.isCancelTermination() && existing.getTerminationDate() != null) {
            String reason = requireCancelReason(updatedData.getTerminationCancelReason());
            compareAndSave(id, user, "TerminationDate", existing.getTerminationDate().toString(), null);
            compareAndSave(id, user, "TerminationCancelReason", null, reason);
            existing.setTerminationDate(null);
        } else if (updatedData.getTerminationDate() != null) {
            compareAndSave(id, user, "TerminationDate",
                    existing.getTerminationDate() != null ? existing.getTerminationDate().toString() : null,
                    updatedData.getTerminationDate().toString());
            existing.setTerminationDate(updatedData.getTerminationDate());
        }

        // CS fields...
        if (updatedData.getReceiptDate() != null) {
            compareAndSave(id, user, "ReceiptDate",
                    existing.getReceiptDate() != null ? existing.getReceiptDate().toString() : null,
                    updatedData.getReceiptDate().toString());
            existing.setReceiptDate(updatedData.getReceiptDate());
        }
        if (updatedData.getCountry() != null) {
            compareAndSave(id, user, "Country", existing.getCountry(), updatedData.getCountry());
            existing.setCountry(updatedData.getCountry());
        }
        if (updatedData.getItemCode() != null) {
            compareAndSave(id, user, "ItemCode", existing.getItemCode(), updatedData.getItemCode());
            existing.setItemCode(updatedData.getItemCode());
        }
        if (updatedData.getProductName() != null) {
            compareAndSave(id, user, "ProductName", existing.getProductName(), updatedData.getProductName());
            existing.setProductName(updatedData.getProductName());
        }
        if (updatedData.getLotNumber() != null) {
            compareAndSave(id, user, "LotNumber", existing.getLotNumber(), updatedData.getLotNumber());
            existing.setLotNumber(updatedData.getLotNumber());
        }
        if (updatedData.getManufacturer() != null) {
            compareAndSave(id, user, "Manufacturer", existing.getManufacturer(), updatedData.getManufacturer());
            existing.setManufacturer(updatedData.getManufacturer());
        }
        if (updatedData.getOccurrenceQty() != null) {
            compareAndSave(id, user, "OccurrenceQty",
                    existing.getOccurrenceQty() != null ? String.valueOf(existing.getOccurrenceQty()) : null,
                    String.valueOf(updatedData.getOccurrenceQty()));
            existing.setOccurrenceQty(updatedData.getOccurrenceQty());
        }
        if (updatedData.getPrimaryCategory() != null) {
            compareAndSave(id, user, "PrimaryCategory", existing.getPrimaryCategory(),
                    updatedData.getPrimaryCategory());
            existing.setPrimaryCategory(updatedData.getPrimaryCategory());
        }
        if (updatedData.getSecondaryCategory() != null) {
            compareAndSave(id, user, "SecondaryCategory", existing.getSecondaryCategory(),
                    updatedData.getSecondaryCategory());
            existing.setSecondaryCategory(updatedData.getSecondaryCategory());
        }
        if (updatedData.getTertiaryCategory() != null) {
            compareAndSave(id, user, "TertiaryCategory", existing.getTertiaryCategory(),
                    updatedData.getTertiaryCategory());
            existing.setTertiaryCategory(updatedData.getTertiaryCategory());
        }
        if (updatedData.getClaimContent() != null) {
            compareAndSave(id, user, "ClaimContent", existing.getClaimContent(), updatedData.getClaimContent());
            existing.setClaimContent(updatedData.getClaimContent());
        }
        if (updatedData.getQualityCheckNeeded() != null) {
            compareAndSave(id, user, "QualityCheckNeeded", existing.getQualityCheckNeeded(),
                    updatedData.getQualityCheckNeeded());
            existing.setQualityCheckNeeded(updatedData.getQualityCheckNeeded());
        }
        if (updatedData.getConsumerReplyNeeded() != null) {
            compareAndSave(id, user, "ConsumerReplyNeeded", existing.getConsumerReplyNeeded(),
                    updatedData.getConsumerReplyNeeded());
            existing.setConsumerReplyNeeded(updatedData.getConsumerReplyNeeded());
        }
        if (updatedData.getProductRetrievalNeeded() != null) {
            compareAndSave(id, user, "ProductRetrievalNeeded", existing.getProductRetrievalNeeded(),
                    updatedData.getProductRetrievalNeeded());
            existing.setProductRetrievalNeeded(updatedData.getProductRetrievalNeeded());
        }
        if (updatedData.getExpectedRetrievalDate() != null) {
            compareAndSave(id, user, "ExpectedRetrievalDate",
                    existing.getExpectedRetrievalDate() != null ? existing.getExpectedRetrievalDate().toString() : null,
                    updatedData.getExpectedRetrievalDate().toString());
            existing.setExpectedRetrievalDate(updatedData.getExpectedRetrievalDate());
        }
        if (updatedData.getClaimPhotos() != null) {
            // [수정] 클레임 사진 리스트 변경 시 삭제 처리
            java.util.List<String> oldPhotos = existing.getClaimPhotos() != null
                    ? new java.util.ArrayList<>(existing.getClaimPhotos())
                    : new java.util.ArrayList<>();
            java.util.List<String> newPhotos = updatedData.getClaimPhotos();
            for (String oldP : oldPhotos) {
                if (!newPhotos.contains(oldP)) {
                    fileStorageService.deleteFile(oldP);
                }
            }

            compareAndSave(id, user, "ClaimPhotos", getListString(existing.getClaimPhotos()),
                    getListString(updatedData.getClaimPhotos()));
            existing.setClaimPhotos(updatedData.getClaimPhotos());
        }

        // Quality/Manufacturer fields...
        if (updatedData.getRecallDate() != null) {
            compareAndSave(id, user, "RecallDate",
                    existing.getRecallDate() != null ? existing.getRecallDate().toString() : null,
                    updatedData.getRecallDate().toString());
            existing.setRecallDate(updatedData.getRecallDate());
        }
        if (updatedData.getRootCauseAnalysis() != null) {
            compareAndSave(id, user, "RootCauseAnalysis", existing.getRootCauseAnalysis(),
                    updatedData.getRootCauseAnalysis());
            existing.setRootCauseAnalysis(updatedData.getRootCauseAnalysis());
        }
        if (updatedData.getPreventativeAction() != null) {
            compareAndSave(id, user, "PreventativeAction", existing.getPreventativeAction(),
                    updatedData.getPreventativeAction());
            existing.setPreventativeAction(updatedData.getPreventativeAction());
        }
        if (updatedData.getManufacturerResponsePdf() != null) {
            // [수정] 제조사 답변 PDF 교체 시 삭제 처리
            if (existing.getManufacturerResponsePdf() != null
                    && !existing.getManufacturerResponsePdf().equals(updatedData.getManufacturerResponsePdf())) {
                fileStorageService.deleteFile(existing.getManufacturerResponsePdf());
            }
            compareAndSave(id, user, "ManufacturerResponsePdf", existing.getManufacturerResponsePdf(),
                    updatedData.getManufacturerResponsePdf());
            existing.setManufacturerResponsePdf(updatedData.getManufacturerResponsePdf());
        }

        // [수정] 품질팀 회수 제품 수령 필드 업데이트 누락분 추가
        if (updatedData.getQualityReceivedReturnedProduct() != null) {
            compareAndSave(id, user, "QualityReceivedReturnedProduct",
                    existing.getQualityReceivedReturnedProduct(), updatedData.getQualityReceivedReturnedProduct());
            existing.setQualityReceivedReturnedProduct(updatedData.getQualityReceivedReturnedProduct());
        }
        if (updatedData.getQualityReceivedDate() != null) {
            compareAndSave(id, user, "QualityReceivedDate",
                    existing.getQualityReceivedDate() != null ? existing.getQualityReceivedDate().toString() : null,
                    updatedData.getQualityReceivedDate().toString());
            existing.setQualityReceivedDate(updatedData.getQualityReceivedDate());
        }

        // [추가] 제조사 전용 기입 필드 업데이트
        if (updatedData.getMfrRootCauseAnalysis() != null) {
            compareAndSave(id, user, "MfrRootCauseAnalysis", existing.getMfrRootCauseAnalysis(),
                    updatedData.getMfrRootCauseAnalysis());
            existing.setMfrRootCauseAnalysis(updatedData.getMfrRootCauseAnalysis());
        }
        if (updatedData.getMfrPreventativeAction() != null) {
            compareAndSave(id, user, "MfrPreventativeAction", existing.getMfrPreventativeAction(),
                    updatedData.getMfrPreventativeAction());
            existing.setMfrPreventativeAction(updatedData.getMfrPreventativeAction());
        }
        if (updatedData.getMfrRecallDate() != null) {
            compareAndSave(id, user, "MfrRecallDate",
                    existing.getMfrRecallDate() != null ? existing.getMfrRecallDate().toString() : null,
                    updatedData.getMfrRecallDate().toString());
            existing.setMfrRecallDate(updatedData.getMfrRecallDate());
        }
        if (updatedData.getMfrRecallStatus() != null) {
            compareAndSave(id, user, "MfrRecallStatus", existing.getMfrRecallStatus(),
                    updatedData.getMfrRecallStatus());
            existing.setMfrRecallStatus(updatedData.getMfrRecallStatus());
        }
        if (updatedData.isCancelMfrTermination() && existing.getMfrTerminationDate() != null) {
            String reason = requireCancelReason(updatedData.getMfrTerminationCancelReason());
            compareAndSave(id, user, "MfrTerminationDate", existing.getMfrTerminationDate().toString(), null);
            compareAndSave(id, user, "MfrTerminationCancelReason", null, reason);
            existing.setMfrTerminationDate(null);
        } else if (updatedData.getMfrTerminationDate() != null) {
            compareAndSave(id, user, "MfrTerminationDate",
                    existing.getMfrTerminationDate() != null ? existing.getMfrTerminationDate().toString() : null,
                    updatedData.getMfrTerminationDate().toString());
            existing.setMfrTerminationDate(updatedData.getMfrTerminationDate());
        }
        // [수정] 비고 및 대책 항목들은 null이 아닌 이상(빈 문자열 포함) 저장되도록 보장
        if (updatedData.getQualityRemarks() != null) {
            compareAndSave(id, user, "QualityRemarks", existing.getQualityRemarks(),
                    updatedData.getQualityRemarks());
            existing.setQualityRemarks(updatedData.getQualityRemarks());
        }
        if (updatedData.getMfrRemarks() != null) {
            compareAndSave(id, user, "MfrRemarks", existing.getMfrRemarks(), updatedData.getMfrRemarks());
            existing.setMfrRemarks(updatedData.getMfrRemarks());
        }

        clearDate(id, user, updatedData, "expectedRetrievalDate", existing.getExpectedRetrievalDate(),
                existing::setExpectedRetrievalDate);
        clearDate(id, user, updatedData, "recallDate", existing.getRecallDate(), existing::setRecallDate);
        clearDate(id, user, updatedData, "qualityReceivedDate", existing.getQualityReceivedDate(),
                existing::setQualityReceivedDate);
        clearDate(id, user, updatedData, "mfrRecallDate", existing.getMfrRecallDate(), existing::setMfrRecallDate);

        // 직접 고른 상태가 우선, 아니면 판정 항목이 바뀐 경우에만 다시 판정한다.
        String qualityStored = existing.getQualityStatus();
        if (chosenQuality != null) {
            existing.setQualityStatus(chosenQuality);
        } else if (!qualityBefore.equals(qualityStageInputs(existing))) {
            determineStatus(existing);
        }
        compareAndSave(id, user, "QualityStatus", qualityStored, existing.getQualityStatus());

        String mfrStored = existing.getMfrStatus();
        if (chosenMfr != null) {
            existing.setMfrStatus(chosenMfr);
        } else if (!mfrBefore.equals(mfrStageInputs(existing))) {
            determineMfrStatus(existing);
        }
        compareAndSave(id, user, "MfrStatus", mfrStored, existing.getMfrStatus());

        boolean mfrSubmitted = (updatedData.getMfrRootCauseAnalysis() != null && !updatedData.getMfrRootCauseAnalysis().isEmpty()) 
                            || (updatedData.getMfrPreventativeAction() != null && !updatedData.getMfrPreventativeAction().isEmpty());

        if (mfrFieldsChanged && mfrSubmitted) {
            if (existing.getIsCriticalClaim() != null && existing.getIsCriticalClaim()) {
                if ("PENDING".equals(existing.getCriticalRequestStatus()) || "RE_REQUESTED".equals(existing.getCriticalRequestStatus())) {
                    existing.setCriticalRequestStatus("SUBMITTED");
                }
            }
        }

        Claim saved = claimRepository.save(existing);

        // 제조사가 대책서/원인분석을 새로 기입하거나 수정하여 저장했을 때 설정된 수신 권한 역할군에게 알림 발송 및 회신 이력 갱신
        if (mfrFieldsChanged && mfrSubmitted) {
            mailDispatchHistoryService.recordReply("CLAIM", saved.getId(), java.time.LocalDateTime.now(), "제조사 원인분석 및 대책서 제출 완료");

            eventPublisher.publishEvent(com.example.ims.event.NotificationEvent.builder()
                .eventType("MFR_SUBMIT_CAPA")
                .sourceDomain("CLAIM")
                .sourceAction("UPDATE")
                .title("제조사 대책서 제출 알림")
                .message(String.format("제조사(%s)에서 클레임 %s에 대한 원인분석 및 대책서를 제출하였습니다.", 
                    saved.getManufacturer(), saved.getClaimNumber()))
                .category("CLAIM")
                .companyName(null)
                .linkUrl(String.format("/claims?claimId=%d", saved.getId()))
                .build());
        }

        // [고도화] 이벤트 발행
        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("CLAIM")
                .entityId(id)
                .action("UPDATE")
                .modifier(modifierName)
                .modifierId(user.getId())
                .modifierUsername(user.getUsername())
                .modifierName(user.getName())
                .modifierCompany(user.getCompanyName())
                .description("클레임 상세 정보 수정: " + existing.getClaimNumber())
                .oldEntity(oldJson)
                .newEntity(saved)
                .build());

        // [일괄 저장] 버퍼링된 변경 이력 일괄 영속화 (Single Batch Save)
        List<ClaimHistory> batch = CLAIM_HISTORY_BATCH.get();
        if (batch != null && !batch.isEmpty()) {
            claimHistoryRepository.saveAll(batch);
        }

        return saved;
    }

    /**
     * 클레임 대시보드용 브랜드별 Top5, 다발 클레임 경보, 기간별 누적 통계를 캐시 기반으로 집계합니다.
     *
     * @param role         사용자 역할
     * @param companyName  소속 회사명
     * @param startDate    차트 시작일
     * @param endDate      차트 종료일
     * @param itemCode     품목코드 필터
     * @param productName  제품명 필터
     * @param manufacturer 제조사 필터
     * @return 클레임 대시보드 통계 DTO
     */
    @Transactional(readOnly = true)
    @org.springframework.cache.annotation.Cacheable(value = "dashboard_stats", key = "{#role, #companyName, #startDate, #endDate, #itemCode, #productName, #manufacturer}")
    public ClaimDashboardDto getDashboardStats(String role, String companyName, String startDate, String endDate,
            String itemCode, String productName, String manufacturer) {
        // Calculate the maximum required period for all KPI cards (at least 1 year ago)
        LocalDate now = LocalDate.now();
        LocalDate oneYearAgo = now.minusYears(1);
        String dbStartDate = (startDate != null && !startDate.isEmpty()) ? startDate : oneYearAgo.toString();

        // Fetch all relevant claims for statistics in a single optimized DB query
        // Ensure we fetch at least from 1 year ago for the KPI cards to be accurate
        LocalDate effectiveStart = LocalDate.parse(dbStartDate);
        if (effectiveStart.isAfter(oneYearAgo)) {
            effectiveStart = oneYearAgo;
        }

        List<Claim> allFilteredClaims = searchClaims(role, companyName, effectiveStart.toString(), endDate, itemCode,
                productName, null, null, null, null, manufacturer, null, null);

        LocalDate oneMonthAgo = now.minusMonths(1);

        // Pre-filter recent claims for top lists (Last 1 Month)
        List<Claim> recentClaims = allFilteredClaims.stream()
                .filter(c -> c.getReceiptDate() != null && !c.getReceiptDate().isBefore(oneMonthAgo))
                .collect(Collectors.toList());

        // 1. Top 5 Products by Brand (Using targeted product lookup instead of findAll)
        Map<String, List<Claim>> byBrand = new HashMap<>();
        Set<String> itemCodes = recentClaims.stream()
                .map(Claim::getItemCode)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<Product> allActiveProducts = itemCodes.isEmpty() ? Collections.emptyList() : productRepository.findByItemCodeIn(itemCodes);
        Map<String, Product> productMap = allActiveProducts.stream()
                .filter(p -> p.getItemCode() != null)
                .collect(Collectors.toMap(Product::getItemCode, p -> p, (p1, p2) -> p1));

        for (Claim c : recentClaims) {
            if (c.getItemCode() == null)
                continue;
            Product p = productMap.get(c.getItemCode());
            String brandName = (p != null && p.getBrand() != null) ? p.getBrand().getName() : "기타(브랜드없음)";
            byBrand.computeIfAbsent(brandName, k -> new ArrayList<>()).add(c);
        }

        Map<String, List<Map<String, Object>>> topProductsByBrand = new HashMap<>();
        for (Map.Entry<String, List<Claim>> entry : byBrand.entrySet()) {
            Map<String, Long> countMap = entry.getValue().stream()
                    .collect(Collectors.groupingBy(
                            c -> c.getItemCode() + "::" + (c.getProductName() != null ? c.getProductName() : ""),
                            Collectors.counting()));

            List<Map<String, Object>> topList = countMap.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .limit(5)
                    .map(e -> {
                        String[] parts = e.getKey().split("::");
                        Map<String, Object> map = new HashMap<>();
                        map.put("itemCode", parts[0]);
                        map.put("productName", parts.length > 1 ? parts[1] : parts[0]);
                        map.put("count", e.getValue());
                        return map;
                    })
                    .collect(Collectors.toList());
            topProductsByBrand.put(entry.getKey(), topList);
        }

        // 2. Top 5 Categories (Last 1 Month)
        List<Map<String, Object>> topCategories = recentClaims.stream()
                .filter(c -> c.getPrimaryCategory() != null)
                .collect(Collectors.groupingBy(Claim::getPrimaryCategory, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(5)
                .map(e -> {
                    Map<String, Object> map = new HashMap<>();
                    map.put("category", e.getKey());
                    map.put("count", e.getValue());
                    return map;
                })
                .collect(Collectors.toList());

        // 3. Repeated Claims Alert (Last 1 Month)
        Map<String, Long> repeatedCounts = recentClaims.stream()
                .filter(c -> c.getItemCode() != null)
                .collect(Collectors.groupingBy(
                        c -> c.getItemCode() + "::" + (c.getPrimaryCategory() != null ? c.getPrimaryCategory() : "미분류")
                                + "::" + (c.getProductName() != null ? c.getProductName() : ""),
                        Collectors.counting()));

        List<Map<String, Object>> alerts = new ArrayList<>();
        for (Map.Entry<String, Long> entry : repeatedCounts.entrySet()) {
            if (entry.getValue() >= 3) {
                String[] parts = entry.getKey().split("::");
                Map<String, Object> alert = new HashMap<>();
                alert.put("itemCode", parts[0]);
                alert.put("category", parts[1]);
                alert.put("productName", parts.length > 2 ? parts[2] : parts[0]);
                alert.put("count", entry.getValue());
                alerts.add(alert);
            }
        }

        // 4. Period Cumulative Stats
        LocalDate thisMonthStart = now.withDayOfMonth(1);
        LocalDate lastMonthStart = now.minusMonths(1).withDayOfMonth(1);
        LocalDate lastMonthEnd = now.withDayOfMonth(1).minusDays(1);

        int currentQ = (now.getMonthValue() - 1) / 3 + 1;
        LocalDate lastQStart;
        LocalDate lastQEnd;
        if (currentQ == 1) {
            lastQStart = LocalDate.of(now.getYear() - 1, 10, 1);
            lastQEnd = LocalDate.of(now.getYear() - 1, 12, 31);
        } else {
            lastQStart = LocalDate.of(now.getYear(), (currentQ - 2) * 3 + 1, 1);
            lastQEnd = lastQStart.plusMonths(3).minusDays(1);
        }

        long thisMonthCount = 0, lastMonthCount = 0, lastQuarterCount = 0, oneYearCount = 0;

        for (Claim c : allFilteredClaims) {
            LocalDate rd = c.getReceiptDate();
            if (rd == null)
                continue;

            if (!rd.isBefore(thisMonthStart))
                thisMonthCount++;
            if (!rd.isBefore(lastMonthStart) && !rd.isAfter(lastMonthEnd))
                lastMonthCount++;
            if (!rd.isBefore(lastQStart) && !rd.isAfter(lastQEnd))
                lastQuarterCount++;
            if (!rd.isBefore(oneYearAgo))
                oneYearCount++;
        }

        // 5. Unclosed Claims (All time, but limited by filtered base)
        List<Claim> unclosedClaims = allFilteredClaims.stream()
                .filter(c -> c.getQualityStatus() == null || !com.example.ims.entity.ClaimStatus.TERMINATED.getValue().equals(c.getQualityStatus()))
                .sorted(Comparator.comparing(Claim::getReceiptDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());

        // 6. Chart Claims (Filter based on user's exact startDate/endDate request)
        final LocalDate reqStart = (startDate != null && !startDate.isEmpty()) ? LocalDate.parse(startDate)
                : oneYearAgo;
        final LocalDate reqEnd = (endDate != null && !endDate.isEmpty()) ? LocalDate.parse(endDate) : now;

        List<Claim> chartClaims = allFilteredClaims.stream()
                .filter(c -> c.getReceiptDate() != null && !c.getReceiptDate().isBefore(reqStart)
                        && !c.getReceiptDate().isAfter(reqEnd))
                .collect(Collectors.toList());

        return ClaimDashboardDto.builder()
                .topProductsByBrand(topProductsByBrand)
                .topCategories(topCategories)
                .repeatedClaimsAlert(alerts)
                .thisMonthCount(thisMonthCount)
                .lastMonthCount(lastMonthCount)
                .lastQuarterCount(lastQuarterCount)
                .oneYearCount(oneYearCount)
                .unclosedClaims(unclosedClaims)
                .allClaims(chartClaims)
                .build();
    }
    /**
     * [고도화] 클레임 목록을 엑셀 파일로 추출합니다.
     */
    public byte[] exportClaims(String username, String role, String companyName, String startDate, String endDate, String itemCode, String productName, String lotNumber, String country, String qualityStatus, String claimNumber, String manufacturer, String sharedFilterStr, Boolean isCriticalClaim) throws java.io.IOException {
        return exportClaims(username, role, companyName, startDate, endDate, itemCode, productName, lotNumber, country, qualityStatus, claimNumber, manufacturer, sharedFilterStr, isCriticalClaim, null);
    }

    public byte[] exportClaims(String username, String role, String companyName, String startDate, String endDate, String itemCode, String productName, String lotNumber, String country, String qualityStatus, String claimNumber, String manufacturer, String sharedFilterStr, Boolean isCriticalClaim, String consumerReplyNeeded) throws java.io.IOException {
        List<Claim> data = searchClaims(role, companyName, startDate, endDate, itemCode, productName, lotNumber, country, qualityStatus, claimNumber, manufacturer, sharedFilterStr, isCriticalClaim, consumerReplyNeeded);
        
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
                .entityType("CLAIM")
                .entityId(0L)
                .action("EXPORT")
                .modifier(modifierName)
                .modifierId(modifierId)
                .modifierUsername(username)
                .modifierName(modifierNameOnly)
                .modifierCompany(modifierCompany)
                .description("클레임 관리 엑셀 다운로드 수행 (내역: " + data.size() + "건)")
                .build());

        String[] headers = {
            "클레임번호", "접수일", "국가", "품목코드", "제품명", "LOT번호", "제조사", "발생수량",
            "고객회신필요", "대분류", "중분류", "품질상태", "제조사상태", "공유여부"
        };
        
        return excelExportService.exportToExcel("클레임내역", headers, data, c -> new Object[]{
            c.getClaimNumber(), c.getReceiptDate() != null ? c.getReceiptDate().toString() : "-",
            c.getCountry(), c.getItemCode(), c.getProductName(), c.getLotNumber(), c.getManufacturer(),
            c.getOccurrenceQty(),
            c.getConsumerReplyNeeded() != null ? c.getConsumerReplyNeeded() : "불필요",
            c.getPrimaryCategory(), c.getSecondaryCategory(),
            c.getQualityStatus(), c.getMfrStatus(), c.isSharedWithManufacturer()
        });
    }

    @Transactional(readOnly = true)
    public java.util.Map<String, Object> getClaimEmailPreview(Long claimId, String templateCode) {
        Claim claim = claimRepository.findById(claimId).orElseThrow(() -> new RuntimeException("클레임을 찾을 수 없습니다."));
        com.example.ims.entity.MailTemplate template = mailTemplateService.getTemplateByCode(templateCode);
        if (template == null) {
            throw new RuntimeException("해당 메일 양식을 찾을 수 없습니다: " + templateCode);
        }

        String manufacturerName = claim.getManufacturer();
        if (manufacturerName == null || manufacturerName.isEmpty()) {
            throw new RuntimeException("해당 클레임에 지정된 제조사가 없습니다.");
        }

        String targetEmailStr = "";
        com.example.ims.entity.Manufacturer mfr = manufacturerRepository.findByName(manufacturerName).orElse(null);
        if (mfr != null && mfr.getEmail() != null) {
            targetEmailStr = mfr.getEmail();
        }

        String subject = emailService.processClaimTemplate(template.getSubject(), claim);
        String body = emailService.processClaimTemplate(template.getBody(), claim);

        java.util.Map<String, Object> preview = new java.util.HashMap<>();
        preview.put("toEmail", targetEmailStr);
        preview.put("subject", subject);
        preview.put("body", body);
        return preview;
    }

    @Transactional
    public void sendEmailToManufacturer(Long claimId, String templateCode, User modifier) {
        Claim claim = claimRepository.findById(claimId).orElseThrow(() -> new RuntimeException("클레임을 찾을 수 없습니다."));
        com.example.ims.entity.MailTemplate template = mailTemplateService.getTemplateByCode(templateCode);
        if (template == null) {
            throw new RuntimeException("해당 메일 양식을 찾을 수 없습니다: " + templateCode);
        }

        String manufacturerName = claim.getManufacturer();
        if (manufacturerName == null || manufacturerName.isEmpty()) {
            throw new RuntimeException("해당 클레임에 지정된 제조사가 없습니다.");
        }

        List<User> manufacturerUsers = userRepository.findByCompanyName(manufacturerName);
        if (manufacturerUsers.isEmpty()) {
            throw new RuntimeException("해당 제조사(" + manufacturerName + ") 소속으로 등록된 사용자가 없습니다.");
        }

        List<String> targetEmails = manufacturerUsers.stream()
                .filter(u -> u.getEmail() != null && !u.getEmail().isEmpty())
                .map(User::getEmail)
                .collect(Collectors.toList());

        if (targetEmails.isEmpty()) {
            throw new RuntimeException("해당 제조사(" + manufacturerName + ") 소속 사용자 중 이메일 주소가 등록된 사용자가 없습니다.");
        }

        for (String targetEmail : targetEmails) {
            emailService.sendDynamicEmail(targetEmail, template, claim);
        }

        String targetEmailList = String.join(", ", targetEmails);

        // 메일 발송 이력 저장
        mailDispatchHistoryService.recordDispatch(
                "CLAIM",
                claim.getId(),
                claim.getClaimNumber(),
                template.getTemplateCode(),
                template.getTemplateName(),
                claim.getManufacturer(),
                targetEmailList,
                emailService.processClaimTemplate(template.getSubject(), claim),
                emailService.processClaimTemplate(template.getBody(), claim),
                modifier != null ? modifier.getName() : "SYSTEM",
                "MANUAL",
                0
        );

        // Audit Log
        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("CLAIM")
                .entityId(claim.getId())
                .action("EMAIL_SENT")
                .modifier(modifier.getName())
                .modifierId(modifier.getId())
                .modifierUsername(modifier.getUsername())
                .modifierName(modifier.getName())
                .modifierCompany(modifier.getCompanyName())
                .description("제조사에 이메일 통보 완료 (템플릿: " + template.getTemplateName() + ", 대상: " + targetEmailList + ")")
                .build());
    }

    /** 발송 전에 저장을 먼저 하는 화면을 위한 수신자 확인 */
    @Transactional(readOnly = true)
    public void checkEmailRecipients(Long claimId, String toEmail) {
        Claim claim = claimRepository.findById(claimId).orElseThrow(() -> new RuntimeException("클레임을 찾을 수 없습니다."));
        recipientGuard.verify(List.of(RecipientGuard.Target.of(claim.getManufacturer(), toEmail)));
    }

    @Transactional
    public boolean sendCustomEmailToManufacturer(Long claimId, java.util.Map<String, String> emailRequest, User modifier) {
        Claim claim = claimRepository.findById(claimId).orElseThrow(() -> new RuntimeException("클레임을 찾을 수 없습니다."));
        
        String toEmail = emailRequest.get("toEmail");
        String subject = emailRequest.get("subject");
        String body = emailRequest.get("body");

        if (toEmail == null || toEmail.trim().isEmpty()) {
            throw new RuntimeException("수신자 메일 주소가 입력되지 않았습니다.");
        }
        if (subject == null || subject.trim().isEmpty()) {
            throw new RuntimeException("메일 제목이 입력되지 않았습니다.");
        }
        if (body == null || body.trim().isEmpty()) {
            throw new RuntimeException("메일 내용이 입력되지 않았습니다.");
        }

        recipientGuard.require(List.of(RecipientGuard.Target.of(claim.getManufacturer(), toEmail)), "CLAIM", claimId);

        boolean isMock = false;
        // 판정한 주소와 같은 방식으로 나눠 보낸다.
        for (String email : RecipientGuard.split(List.of(toEmail))) {
            isMock = emailService.sendCustomEmail(email, subject, body);
        }

        // 메일 발송 일시 기록 및 제조사 자동 공유 설정
        claim.setEmailSentAt(java.time.LocalDateTime.now());
        if (!claim.isSharedWithManufacturer()) {
            compareAndSave(claimId, modifier, "SharedWithManufacturer", "false", "true");
            claim.setSharedWithManufacturer(true);
        }
        claimRepository.save(claim);

        // 메일 발송 이력 저장
        mailDispatchHistoryService.recordDispatch(
                "CLAIM",
                claim.getId(),
                claim.getClaimNumber(),
                "CUSTOM_CLAIM_MAIL",
                "직접 작성 메일",
                claim.getManufacturer(),
                toEmail,
                subject,
                body,
                modifier != null ? modifier.getName() : "SYSTEM",
                "MANUAL",
                0
        );

        // Audit Log
        eventPublisher.publishEvent(com.example.ims.event.EntityChangeEvent.builder()
                .entityType("CLAIM")
                .entityId(claim.getId())
                .action("EMAIL_SENT")
                .modifier(modifier.getName())
                .modifierId(modifier.getId())
                .modifierUsername(modifier.getUsername())
                .modifierName(modifier.getName())
                .modifierCompany(modifier.getCompanyName())
                .description("제조사에 커스텀 이메일 발송 완료 (대상: " + toEmail + ")")
                .build());

        return isMock;
    }

    private String cleanCompanyName(String name) {
        if (name == null) return "";
        int idx = name.indexOf("•");
        if (idx != -1) {
            name = name.substring(0, idx);
        }
        return name.replace("(주)", "").replace("주식회사", "").trim();
    }

    /**
     * 크리티컬 클레임에 대해 제조사에게 원인분석 및 재발방지대책 보완을 재요청합니다.
     *
     * @param claimId  클레임 ID
     * @param reason   재요청 사유
     * @param username 요청자 계정명
     * @return 갱신된 클레임 엔티티
     */
    @Transactional
    public Claim reRequestCriticalCapa(Long claimId, String reason, String username) {
        Claim claim = claimRepository.findById(claimId)
                .orElseThrow(() -> new IllegalArgumentException("Claim not found."));
        if (claim.getIsCriticalClaim() == null || !claim.getIsCriticalClaim()) {
            throw new IllegalStateException("해당 클레임은 크리티컬 클레임이 아닙니다.");
        }
        claim.setCriticalRequestStatus("RE_REQUESTED");
        String mfrStored = claim.getMfrStatus();
        claim.setMfrStatus("대책 재요청");
        userRepository.findByUsername(username)
                .ifPresent(user -> compareAndSave(claimId, user, "MfrStatus", mfrStored, "대책 재요청"));
        if (reason != null && !reason.trim().isEmpty()) {
            claim.setQualityRemarks((claim.getQualityRemarks() != null ? claim.getQualityRemarks() + "\n" : "") + "[대책 재요청 사유] " + reason);
        }
        log.info(">>>> [CRITICAL CLAIM] Re-requested CAPA for Claim: {}, User: {}", claim.getClaimNumber(), username);
        
        // [알림 연동] 제조사에 대책 재요청 알림 생성
        if (claim.getManufacturer() != null) {
            eventPublisher.publishEvent(com.example.ims.event.NotificationEvent.builder()
                .eventType("RE_REQUEST_CAPA")
                .sourceDomain("CLAIM")
                .sourceAction("UPDATE")
                .title("대책서 재요청 알림")
                .message(String.format("품목 %s(Lot: %s)에 대한 클레임(%s) 원인분석 및 재발방지대책의 보완(재요청)이 요청되었습니다. 재작성 바랍니다.", 
                    claim.getProductName(), claim.getLotNumber() != null ? claim.getLotNumber() : "-", claim.getClaimNumber()))
                .category("CLAIM")
                .companyName(claim.getManufacturer())
                .linkUrl(String.format("/claims?claimId=%d", claim.getId()))
                .build());
        }

        return claimRepository.save(claim);
    }
}
