package com.example.ims.service;

import com.example.ims.dto.DashboardDTO;
import com.example.ims.dto.DashboardItemDTO;
import com.example.ims.dto.DashboardStatsDTO;
import com.example.ims.entity.AuditLog;
import com.example.ims.entity.Claim;
import com.example.ims.entity.Product;
import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;
import com.example.ims.entity.ManufacturerAudit;
import com.example.ims.repository.AuditLogRepository;
import com.example.ims.repository.ClaimRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.repository.WmsInboundRepository;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.repository.ManufacturerAuditRepository;
import com.example.ims.repository.DashboardLayoutRepository;
import com.example.ims.repository.RoleRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.ims.config.RoleConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 시스템 대시보드 위젯 데이터 및 통계 지표 집계를 담당하는 핵심 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 로그인 사용자의 역할(ADMIN, QUALITY, SALES, MANUFACTURER 등)과 권한에 따라
 * 맞춤형 대시보드 위젯 데이터, 동적 레이아웃 구성 및 품질/클레임/감리 KPI 통계를 제공합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>역할별 대시보드 목록 데이터(신규 제품, 미승인 사용자, 감사로그, 품질입고, 클레임, 생산감리 등 Top 50) 조회</li>
 *   <li>{@link com.example.ims.entity.Role}에 매핑된 {@code DashboardLayout} JSON 파싱 및 기본 위젯 Fallback 제공</li>
 *   <li>품질 합격률, 당월 클레임 건수, 제조사 감사 등급 분포(DB GROUP BY), 생산감리 현황 통계 산출</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>{@code @Cacheable(value = "dashboard")} 및 {@code @Cacheable(value = "dashboard_stats")}로 반복 조회 부하 절감</li>
 *   <li>{@code @Transactional(readOnly = true)} 적용</li>
 *   <li>{@code ROLE_MANUFACTURER} 계정은 본인 소속 회사 데이터만 필터링하여 수평 격리</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link ProductRepository}, {@link ClaimRepository}, {@link WmsInboundRepository},
 * {@link ProductionAuditRepository}, {@link ManufacturerAuditRepository}, {@link RoleService}</p>
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final AuditLogRepository auditLogRepository;
    private final WmsInboundRepository wmsInboundRepository;
    private final ClaimRepository claimRepository;
    private final RoleService roleService;
    private final ProductionAuditRepository productionAuditRepository;
    private final ManufacturerAuditRepository manufacturerAuditRepository;
    private final DashboardLayoutRepository dashboardLayoutRepository;
    private final RoleRepository roleRepository;
    private final PermissionService permissionService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @org.springframework.beans.factory.annotation.Value("${app.dashboard.default-months:3}")
    private int defaultMonths = 3;

    /**
     * 현재 로그인한 사용자의 정보를 바탕으로 대시보드 데이터를 조회합니다.
     * 
     * @param user 현재 세션의 사용자 엔티티
     * @return 위젯 데이터 및 레이아웃 설정이 포함된 DashboardDTO
     */
    @org.springframework.cache.annotation.Cacheable(value = "dashboard", key = "#user.username + ':' + #user.role + ':' + #root.target.sectionCells(#user)")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public DashboardDTO getDashboardData(User user) {
        String role = effectiveRole(user);
        String accountCompany = ManufacturerScope.companyName(user);
        String company = accountCompany != null && !accountCompany.isBlank() ? accountCompany.trim() : null;

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime periodStart = now.minusMonths(defaultMonths);
        LocalDateTime twoWeeksAgo = now.minusWeeks(2);

        DashboardDTO.DashboardDTOBuilder builder = DashboardDTO.builder();

        // 1. Common Logic: Recent Claims (Limited to 50)
        if ("ROLE_MANUFACTURER".equals(role)) {
            String mfrName = (user.getManufacturer() != null) ? user.getManufacturer().getName() : user.getCompanyName();
            builder.recentClaims(claimRepository
                    .findTop50ByManufacturerAndSharedWithManufacturerTrueAndReceiptDateAfterOrderByReceiptDateDesc(ManufacturerScope.filterName(mfrName),
                            periodStart.toLocalDate())
                    .stream().map(this::mapClaimToItem).collect(Collectors.toList()));
        } else {
            builder.recentClaims(
                    claimRepository.findTop50ByReceiptDateAfterOrderByReceiptDateDesc(periodStart.toLocalDate())
                            .stream().map(this::mapClaimToItem).collect(Collectors.toList()));
        }

        // 2. Role-specific Logic
        if (RoleConstants.ADMIN.equals(role)) {
            builder.newProducts(productRepository.findTop50ByCreatedAtAfterOrderByCreatedAtDesc(periodStart)
                    .stream().map(this::mapProductToItem).collect(Collectors.toList()));

            builder.pendingUsers(userRepository.findByEnabledFalse()
                    .stream().map(this::mapUserToItem).collect(Collectors.toList()));

            builder.auditLogs(auditLogRepository.findTop50ByModifiedAtAfterOrderByModifiedAtDesc(periodStart)
                    .stream().map(this::mapAuditLogToItem).collect(Collectors.toList()));

            builder.qualityInbounds(wmsInboundRepository.findTop50ByInboundDateAfterOrderByInboundDateDesc(periodStart)
                    .stream().map(this::mapWmsInboundToItem).collect(Collectors.toList()));

            builder.pendingDimensions(productRepository.findTop50ByDimensionsStatus("가안")
                    .stream().map(this::mapProductToItem).collect(Collectors.toList()));

            builder.confirmedDimensions(
                    productRepository.findTop50ByCreatedAtAfterAndDimensionsStatus(periodStart, "확정")
                            .stream().map(this::mapProductToItem).collect(Collectors.toList()));

        } else if (isQualityDept(user, role)) {
            builder.newProducts(productRepository.findTop50ByCreatedAtAfterOrderByCreatedAtDesc(twoWeeksAgo)
                    .stream().map(this::mapProductToItem).collect(Collectors.toList()));

            builder.qualityInbounds(wmsInboundRepository.findTop50ByInboundDateAfterOrderByInboundDateDesc(periodStart)
                    .stream().map(this::mapWmsInboundToItem).collect(Collectors.toList()));

            builder.pendingDimensions(productRepository.findTop50ByDimensionsStatus("가안")
                    .stream().map(this::mapProductToItem).collect(Collectors.toList()));

            builder.confirmedDimensions(
                    productRepository.findTop50ByCreatedAtAfterAndDimensionsStatus(twoWeeksAgo, "확정")
                            .stream().map(this::mapProductToItem).collect(Collectors.toList()));

        } else if (isSalesDept(user, role)) {
            builder.newProducts(productRepository.findTop50ByCreatedAtAfterOrderByCreatedAtDesc(twoWeeksAgo)
                    .stream().map(this::mapProductToItem).collect(Collectors.toList()));

            builder.confirmedDimensions(
                    productRepository.findTop50ByCreatedAtAfterAndDimensionsStatus(periodStart, "확정")
                            .stream().map(this::mapProductToItem).collect(Collectors.toList()));

        } else if (RoleConstants.MANUFACTURER.equals(role)) {
            builder.qualityInbounds(wmsInboundRepository
                    .findTop50ByManufacturerAndInboundDateAfterOrderByInboundDateDesc(ManufacturerScope.filterName(company), periodStart)
                    .stream().map(this::mapWmsInboundToItem).collect(Collectors.toList()));
        }

        // 3. Production Audit Dashboard Logic
        if (RoleConstants.ADMIN.equals(role) || isQualityDept(user, role)) {
            // Managers: Review = SUBMITTED, Progress = PENDING (no audit yet)
            builder.needsAuditReview(
                    productionAuditRepository.findTop50ByStatusAndIsDeletedFalseOrderByUploadDateDesc("SUBMITTED")
                            .stream().map(this::mapAuditToItem).collect(Collectors.toList()));

            builder.needsAuditProgress(productionAuditRepository.findPendingProducts()
                    .stream().map(this::mapProductToItem).collect(Collectors.toList()));
        } else if ("ROLE_MANUFACTURER".equals(role)) {
            // Manufacturers: Progress = (Disclosed & PENDING) OR REJECTED
            List<DashboardItemDTO> mfrProgress = new ArrayList<>();

            // 1. Pending products (disclosed)
            mfrProgress.addAll(productionAuditRepository.findPendingProductsByManufacturerAndIsDisclosedTrue(ManufacturerScope.filterName(company))
                    .stream().map(this::mapProductToItem).collect(Collectors.toList()));

            // 2. Rejected audits
            mfrProgress.addAll(productionAuditRepository
                    .findTop50ByManufacturerNameAndStatusAndIsDisclosedTrueAndIsDeletedFalseOrderByUploadDateDesc(
                            company, "REJECTED")
                    .stream().map(this::mapAuditToItem).collect(Collectors.toList()));

            builder.needsAuditProgress(mfrProgress);
        }

        // 4. New Logic: Manufacturer Quality Responses Complete (Admin, Quality, Sales)
        try {
            if (isQualityDept(user, role) || isSalesDept(user, role)) {
                builder.completedMfrClaims(claimRepository
                        .findTop50ByMfrTerminationDateAfterOrderByMfrTerminationDateDesc(periodStart.toLocalDate())
                        .stream().map(this::mapClaimToItem).collect(Collectors.toList()));
            }
        } catch (Exception ignored) {
            builder.completedMfrClaims(new ArrayList<>());
        }

        // 구역별 조회 칸이 없으면 해당 구역을 비운다
        if (!canViewSection(user, CLAIM_MENU)) {
            builder.recentClaims(new ArrayList<>()).completedMfrClaims(new ArrayList<>());
        }
        if (!canViewSection(user, AUDIT_MENU)) {
            builder.needsAuditReview(new ArrayList<>()).needsAuditProgress(new ArrayList<>());
        }
        if (!canViewSection(user, INBOUND_MENU)) {
            builder.qualityInbounds(new ArrayList<>());
        }

        // 5. Dashboard Layout Configuration
        builder.widgetConfig(getWidgetConfigForUser(user));

        return builder.build();
    }

    /**
     * 사용자의 역할에 매핑된 위젯 구성 리스트를 가져옵니다.
     * 1. Role 엔티티에 직접 할당된 대시보드 레이아웃(DashboardLayout)을 우선 확인합니다.
     * 2. 할당된 레이아웃이 없거나 로드 실패 시, 역할별 기본 위젯 설정을 반환합니다.
     * 
     * @param user 대상 사용자
     * @return 위젯 키 리스트 (예: ["WIDGET_NEW_PRODUCTS", ...])
     */
    private List<String> getWidgetConfigForUser(User user) {
        String roleKey = effectiveRole(user);
        if (roleKey == null || roleKey.isEmpty()) {
            return getDefaultWidgetsForRole("");
        }

        // 1. Try to find assigned layout in Role entity
        com.example.ims.entity.Role roleEntity = roleRepository.findByRoleKey(roleKey).orElse(null);
        if (roleEntity != null && roleEntity.getDashboardLayoutId() != null) {
            return dashboardLayoutRepository.findById(roleEntity.getDashboardLayoutId())
                    .map(layout -> {
                        try {
                            return objectMapper.readValue(layout.getWidgetConfig(), new TypeReference<List<String>>() {
                            });
                        } catch (Exception e) {
                            return getDefaultWidgetsForRole(roleKey);
                        }
                    })
                    .orElseGet(() -> getDefaultWidgetsForRole(roleKey));
        }

        // 2. Fallback to Role-based defaults
        return getDefaultWidgetsForRole(roleKey);
    }

    /**
     * 대시보드 레이아웃 설정이 없는 경우 사용하는 역할별 기본 하드코딩 설정입니다.
     * 시스템 초기화 단계에서 유연성을 확보하기 위한 Fallback 로직입니다.
     * 
     * @param role 역할 키 (예: ROLE_ADMIN)
     * @return 기본 위젯 키 리스트
     */
    private List<String> getDefaultWidgetsForRole(String role) {
        if (RoleConstants.ADMIN.equals(role)) {
            return List.of(
                    "WIDGET_ANNOUNCEMENTS",
                    "WIDGET_QUALITY_STATS", "WIDGET_CLAIM_TREND", "WIDGET_AUDIT_GRADE",
                    "WIDGET_NEW_PRODUCTS", "WIDGET_PENDING_USERS", "WIDGET_AUDIT_LOGS",
                    "WIDGET_QUALITY_INBOUNDS", "WIDGET_PENDING_DIMENSIONS", "WIDGET_CONFIRMED_DIMENSIONS",
                    "WIDGET_RECENT_CLAIMS", "WIDGET_MFR_COMPLETED_CLAIMS", "WIDGET_AUDIT_REVIEW",
                    "WIDGET_AUDIT_PROGRESS");
        } else if ("ROLE_QUALITY".equals(role)) {
            return List.of(
                    "WIDGET_ANNOUNCEMENTS",
                    "WIDGET_QUALITY_STATS", "WIDGET_CLAIM_TREND", "WIDGET_AUDIT_GRADE",
                    "WIDGET_NEW_PRODUCTS", "WIDGET_QUALITY_INBOUNDS", "WIDGET_PENDING_DIMENSIONS",
                    "WIDGET_CONFIRMED_DIMENSIONS", "WIDGET_RECENT_CLAIMS", "WIDGET_MFR_COMPLETED_CLAIMS",
                    "WIDGET_AUDIT_REVIEW", "WIDGET_AUDIT_PROGRESS");
        } else if ("ROLE_MANUFACTURER".equals(role)) {
            return List.of("WIDGET_ANNOUNCEMENTS", "WIDGET_QUALITY_STATS", "WIDGET_CLAIM_TREND", "WIDGET_QUALITY_INBOUNDS", "WIDGET_RECENT_CLAIMS", "WIDGET_AUDIT_PROGRESS");
        } else if ("ROLE_SALES".equals(role)) {
            return List.of("WIDGET_ANNOUNCEMENTS", "WIDGET_CLAIM_TREND", "WIDGET_NEW_PRODUCTS", "WIDGET_CONFIRMED_DIMENSIONS", "WIDGET_RECENT_CLAIMS",
                    "WIDGET_MFR_COMPLETED_CLAIMS");
        } else {
            // Default for any other role
            return List.of("WIDGET_ANNOUNCEMENTS", "WIDGET_QUALITY_STATS", "WIDGET_CLAIM_TREND", "WIDGET_NEW_PRODUCTS", "WIDGET_RECENT_CLAIMS");
        }
    }

    private static final String CLAIM_MENU = "claims";
    private static final String AUDIT_MENU = "qualityPhotoAudit";
    private static final String INBOUND_MENU = "quality";

    private boolean canViewSection(User user, String menuKey) {
        return DepartmentPositionService.isAdmin(user)
                || permissionService.cellCan(user, menuKey, "VIEW");
    }

    /** 캐시 키에 쓰는 구역별 조회 칸 상태. */
    public String sectionCells(User user) {
        return "" + canViewSection(user, CLAIM_MENU) + canViewSection(user, AUDIT_MENU) + canViewSection(user, INBOUND_MENU);
    }

    /** 역할이 여러 개("ROLE_ADMIN,...")여도 관리자 역할이 있으면 관리자 화면을 보여 준다. */
    private static String effectiveRole(User user) {
        if (DepartmentPositionService.isAdmin(user)) {
            return RoleConstants.ADMIN;
        }
        return ManufacturerScope.isManufacturer(user) ? RoleConstants.MANUFACTURER : user.getRole();
    }

    private boolean isQualityDept(User user, String role) {
        if (role == null || RoleConstants.MANUFACTURER.equals(role))
            return false;
        Boolean override = permissionService.featureOverride(user, "DASHBOARD_QUALITY_VIEW");
        if (override != null)
            return override;
        try {
            return roleService.hasPermission(role, "DASHBOARD_QUALITY_VIEW");
        } catch (Exception e) {
            return RoleConstants.QUALITY.equals(role) || RoleConstants.ADMIN.equals(role);
        }
    }

    private boolean isSalesDept(User user, String role) {
        if (role == null || RoleConstants.MANUFACTURER.equals(role))
            return false;
        Boolean override = permissionService.featureOverride(user, "DASHBOARD_SALES_VIEW");
        if (override != null)
            return override;
        try {
            return roleService.hasPermission(role, "DASHBOARD_SALES_VIEW");
        } catch (Exception e) {
            return RoleConstants.SALES.equals(role) || RoleConstants.ADMIN.equals(role);
        }
    }

    // Mapping Helpers
    @SuppressWarnings("deprecation")
    private DashboardItemDTO mapProductToItem(Product p) {
        String mName = p.getManufacturerInfo() != null ? p.getManufacturerInfo().getName() : (p.getManufacturer() != null ? p.getManufacturer() : "");

        return DashboardItemDTO.builder()
                .id(p.getId())
                .code(p.getItemCode())
                .name(p.getProductName())
                .status(p.getDimensions() != null ? p.getDimensions().getStatus() : null)
                .date(p.getCreatedAt() != null ? p.getCreatedAt().format(DATE_FORMATTER) : "")
                .extraInfo(createExtraInfo(
                        "isMaster", p.isMaster(),
                        "isPlanningSet", p.isPlanningSet(),
                        "manufacturer", mName))
                .build();
    }

    private DashboardItemDTO mapUserToItem(User u) {
        return DashboardItemDTO.builder()
                .id(u.getId())
                .code(u.getUsername())
                .name(u.getName())
                .category(u.getCompanyName())
                .build();
    }

    private DashboardItemDTO mapAuditLogToItem(AuditLog log) {
        return DashboardItemDTO.builder()
                .id(log.getId())
                .status(log.getAction())
                .name(log.getDescription())
                .date(log.getModifiedAt() != null ? log.getModifiedAt().format(DATE_FORMATTER) : "")
                .category(log.getEntityType())
                .build();
    }

    private DashboardItemDTO mapWmsInboundToItem(WmsInbound w) {
        return DashboardItemDTO.builder()
                .id(w.getId())
                .code(w.getItemCode())
                .name(w.getProductName())
                .status(w.getOverallStatus() != null ? w.getOverallStatus().getLabel() : "")
                .date(w.getInboundDate() != null ? w.getInboundDate().format(DATE_FORMATTER) : "")
                .category(w.getManufacturer())
                .extraInfo(createExtraInfo(
                        "quantity", w.getQuantity() != null ? w.getQuantity() : 0,
                        "lotNumber", w.getLotNumber() != null ? w.getLotNumber() : ""))
                .build();
    }

    private DashboardItemDTO mapClaimToItem(Claim c) {
        return DashboardItemDTO.builder()
                .id(c.getId())
                .code(c.getItemCode())
                .name(c.getProductName())
                .status(c.getQualityStatus())
                .date(c.getReceiptDate() != null ? c.getReceiptDate().format(DATE_FORMATTER) : "")
                .category(c.getManufacturer())
                .extraInfo(createExtraInfo(
                        "lotNumber", c.getLotNumber() != null ? c.getLotNumber() : "",
                        "country", c.getCountry() != null ? c.getCountry() : "국내",
                        "primaryCategory", c.getPrimaryCategory() != null ? c.getPrimaryCategory() : ""))
                .build();
    }

    private DashboardItemDTO mapAuditToItem(com.example.ims.entity.ProductionAudit a) {
        return DashboardItemDTO.builder()
                .id(a.getId())
                .code(a.getItemCode())
                .name(a.getProductName())
                .status(a.getStatus())
                .date(a.getUploadDate() != null ? a.getUploadDate().format(DATE_FORMATTER) : "")
                .category(a.getManufacturerName())
                .extraInfo(createExtraInfo(
                        "productionDate",
                        a.getProductionDate() != null ? a.getProductionDate().format(DATE_FORMATTER) : "",
                        "isAudit", true))
                .build();
    }

    private java.util.Map<String, Object> createExtraInfo(Object... keysValues) {
        java.util.Map<String, Object> map = new java.util.HashMap<>();
        for (int i = 0; i < keysValues.length; i += 2) {
            if (keysValues[i] != null) {
                map.put(keysValues[i].toString(), keysValues[i + 1]);
            }
        }
        return map;
    }

    /**
     * 로그인 사용자의 역할과 소속 회사 기준으로 품질 합격률, 클레임, 감사 등급 및 생산감리 통계를 캐시하여 조회합니다.
     *
     * @param user 현재 인증된 사용자 엔티티
     * @return 대시보드 통계 DTO
     */
    @org.springframework.cache.annotation.Cacheable(value = "dashboard_stats", key = "#user.username + ':' + #user.role + ':' + #root.target.sectionCells(#user)")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public DashboardStatsDTO getDashboardStats(User user) {
        String accountCompany = ManufacturerScope.companyName(user);
        String company = accountCompany != null && !accountCompany.isBlank() ? accountCompany.trim() : null;
        String role = effectiveRole(user);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime periodStart = now.minusMonths(defaultMonths);

        // 1. WMS 입고 통계 (합격율)
        List<WmsInbound> inbounds;
        boolean inboundVisible = canViewSection(user, INBOUND_MENU);
        if (!inboundVisible) {
            inbounds = new ArrayList<>();
        } else if ("ROLE_MANUFACTURER".equals(role)) {
            inbounds = wmsInboundRepository.findTop50ByManufacturerAndInboundDateAfterOrderByInboundDateDesc(ManufacturerScope.filterName(company), periodStart);
        } else {
            inbounds = wmsInboundRepository.findTop50ByInboundDateAfterOrderByInboundDateDesc(periodStart);
        }
        
        long totalInbounds = inbounds.size();
        long passInbounds = inbounds.stream()
                .filter(w -> w.getOverallStatus() != null && "합격".equals(w.getOverallStatus().getLabel()))
                .count();
        double qualityPassRate = totalInbounds > 0 ? ((double) passInbounds / totalInbounds) * 100.0 : 0.0;

        // 2. CX 클레임 건수 (당월)
        List<Claim> claims;
        if (!canViewSection(user, CLAIM_MENU)) {
            claims = new ArrayList<>();
        } else if ("ROLE_MANUFACTURER".equals(role)) {
            claims = claimRepository.findTop50ByManufacturerAndSharedWithManufacturerTrueAndReceiptDateAfterOrderByReceiptDateDesc(
                    ManufacturerScope.filterName(company), periodStart.toLocalDate());
        } else {
            claims = claimRepository.findTop50ByReceiptDateAfterOrderByReceiptDateDesc(periodStart.toLocalDate());
        }

        long claimCountThisMonth = claims.size();
        java.util.Map<String, Long> claimByCategory = claims.stream()
                .filter(c -> c.getPrimaryCategory() != null && !c.getPrimaryCategory().isEmpty())
                .collect(Collectors.groupingBy(Claim::getPrimaryCategory, Collectors.counting()));

        // 3. 제조사 등급 및 Audit 현황 (DB 레벨 GROUP BY 집계 쿼리로 N+1 및 메모리 풀스캔 제거)
        String auditMfrName = "ROLE_MANUFACTURER".equals(role) ? ManufacturerScope.filterName(company) : null;
        // row = [등급, 제조사명, 건수]
        List<Object[]> gradeCounts = manufacturerAuditRepository.countByGradeAndManufacturer();
        java.util.Map<String, Long> auditGradeDistribution = new java.util.HashMap<>();
        if (gradeCounts != null) {
            for (Object[] row : gradeCounts) {
                if (row != null && row.length >= 3 && row[0] != null && row[2] != null
                        && (auditMfrName == null || ManufacturerScope.sameCompany(auditMfrName, (String) row[1]))) {
                    auditGradeDistribution.merge(row[0].toString(), ((Number) row[2]).longValue(), Long::sum);
                }
            }
        }

        // Production Audit Status
        List<com.example.ims.entity.ProductionAudit> approvedAudits;
        if ("ROLE_MANUFACTURER".equals(role)) {
            approvedAudits = productionAuditRepository.findTop50ByManufacturerNameAndStatusAndIsDisclosedTrueAndIsDeletedFalseOrderByUploadDateDesc(ManufacturerScope.filterName(company), "APPROVED");
        } else {
            approvedAudits = productionAuditRepository.findTop50ByStatusAndIsDeletedFalseOrderByUploadDateDesc("APPROVED");
        }

        java.util.Map<String, Long> productionAuditStatus = new java.util.HashMap<>();
        if ("ROLE_MANUFACTURER".equals(role)) {
            long pending = productionAuditRepository.findPendingProductsByManufacturerAndIsDisclosedTrue(ManufacturerScope.filterName(company)).size();
            productionAuditStatus.put("PENDING", pending);
            productionAuditStatus.put("APPROVED", (long) approvedAudits.size());
        } else {
            long pending = productionAuditRepository.findPendingProducts().size();
            long submitted = productionAuditRepository.findTop50ByStatusAndIsDeletedFalseOrderByUploadDateDesc("SUBMITTED").size();
            productionAuditStatus.put("PENDING", pending);
            productionAuditStatus.put("SUBMITTED", submitted);
            productionAuditStatus.put("APPROVED", (long) approvedAudits.size());
        }

        if (!canViewSection(user, AUDIT_MENU)) {
            productionAuditStatus.clear();
        }

        return DashboardStatsDTO.builder()
                .qualityPassRate(inboundVisible && totalInbounds > 0 ? Math.round(qualityPassRate * 10.0) / 10.0 : null)
                .qualityTotal(inboundVisible ? totalInbounds : null)
                .claimCountThisMonth(claimCountThisMonth)
                .claimByCategory(claimByCategory)
                .auditGradeDistribution(auditGradeDistribution)
                .productionAuditStatus(productionAuditStatus)
                .build();
    }
}
