package com.example.ims.service;

import com.example.ims.entity.DynamicScreen;
import com.example.ims.entity.MasterDataSource;
import com.example.ims.entity.ScreenGridColumn;
import com.example.ims.entity.ScreenSearchField;
import com.example.ims.entity.SearchFieldCatalog;
import com.example.ims.entity.User;
import com.example.ims.entity.SalesChannel;
import com.example.ims.repository.DynamicScreenRepository;
import com.example.ims.repository.MasterDataSourceRepository;
import com.example.ims.repository.ScreenGridColumnRepository;
import com.example.ims.repository.ScreenSearchFieldRepository;
import com.example.ims.repository.SearchFieldCatalogRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.repository.SalesChannelRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 멱등적(Idempotent) 시스템 초기화 및 스키마/데이터 복구 서비스
 *
 * <p>
 * <b>[기능 정의]</b><br>
 * 애플리케이션 기동 시 데이터베이스 스키마 보정, 관리자/역할/대시보드 레이아웃/페이지 가이드/메일 템플릿/유통채널/제조사 등
 * 핵심 기준 데이터의 시딩(Seeding) 및 정합성 복구를 수행합니다.
 *
 * <p>
 * <b>[주요 역할]</b>
 * <ul>
 * <li>각 초기화 작업을 독립 트랜잭션({@link TransactionTemplate})으로 격리
 * 실행({@link #runIsolated})하여 개별 실패가 전체 부팅을 중단시키지 않도록 보호</li>
 * <li>최상위 관리자({@code admin}) 계정 활성화·잠금 해제·초기 비밀번호 동기화</li>
 * <li>7대 시스템 역할({@code ROLE_ADMIN} ~ {@code ROLE_DEVICE}) 및 사용자 수정 권한 보존
 * 시딩({@link #seedAndRepairRoles})</li>
 * <li>{@code app.init.repair-schema-on-startup} 및
 * {@code app.init.seed-dummy-data} 플래그에 따른 선택적 스키마 보정 및 테스트 데이터 적재</li>
 * </ul>
 *
 * <p>
 * <b>[트랜잭션/보안/성능 정책]</b>
 * <ul>
 * <li>{@link TransactionTemplate}을 통해 태스크 단위로 트랜잭션을 격리합니다.</li>
 * <li>기존 역할의 {@code allowed_menus}/{@code allowed_permissions}는 비어 있는 경우에만 기본값을
 * 채워 운영 중 커스텀 권한을 영구 보존합니다.</li>
 * <li>기동 시 DB 연결 체크({@code SELECT 1})를 선행하여 환경변수 미설정 시 로그 폭주를 방지합니다.</li>
 * </ul>
 *
 * <p>
 * <b>[연관 컴포넌트]</b><br>
 * {@link JdbcTemplate}, {@link UserRepository}, {@link PasswordEncoder},
 * {@link TransactionTemplate},
 * {@link MailCategoryService}, {@link MailTemplateService},
 * {@link DocumentRequestService}
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SystemInitializationService {

        private final JdbcTemplate jdbcTemplate;
        private final UserRepository userRepository;
        private final PasswordEncoder passwordEncoder;
        private final org.springframework.core.env.Environment env;
        private final MailCategoryService mailCategoryService;
        private final MailTemplateService mailTemplateService;
        private final SalesChannelRepository salesChannelRepository;
        private final DocumentRequestService documentRequestService;
        private final com.example.ims.repository.ChannelNoteCategoryRepository categoryRepository;
        private final com.example.ims.repository.ChannelSpecialNoteRepository noteRepository;
        private final TransactionTemplate transactionTemplate;
        private final OfficialRecordPolicyService officialRecordPolicyService;
        private final CsvValidationService csvValidationService;
        private final DynamicScreenRepository dynamicScreenRepository;
        private final MasterDataSourceRepository masterDataSourceRepository;
        private final SearchFieldCatalogRepository searchFieldCatalogRepository;
        private final ScreenSearchFieldRepository screenSearchFieldRepository;
        private final ScreenGridColumnRepository screenGridColumnRepository;

        @org.springframework.beans.factory.annotation.Value("${app.init.seed-dummy-data:false}")
        private boolean seedDummyData;

    @org.springframework.beans.factory.annotation.Value("${app.init.repair-schema-on-startup:false}")
    private boolean repairSchemaOnStartup;

        /**
         * 개별 초기화 태스크를 독립적인 트랜잭션 경계 내에서 실행하고 예외 발생 시 로깅 후 격리합니다.
         *
         * @param taskName 실행 태스크 식별명
         * @param task     실행할 Runnable 작업
         */
        private void runIsolated(String taskName, Runnable task) {
                try {
                        transactionTemplate.executeWithoutResult(status -> task.run());
                } catch (Exception e) {
                        log.error(">>>> [SYSTEM INIT] [ERROR] Failed during task '{}': {}", taskName, e.getMessage(),
                                        e);
                }
        }

        /**
         * 시스템 기동 시 DB 연결을 확인한 뒤 스키마 보정, 관리자 계정 복구, 역할·기준정보 시딩 및 데이터 정합성 점검을 순차 실행합니다.
         *
         * @param adminInitialPassword 환경변수로 전달된 관리자 초기 비밀번호 (선택)
         */
        /**
         * 운영(`prod`) 프로파일 기동 시 초기 관리자 비밀번호(`ADMIN_INITIAL_PASSWORD`) 보안 정책을 검증합니다.
         * null, 공백, 8자 미만, 또는 기본 개발용 약한 비밀번호가 감지되면 즉시 {@link IllegalStateException}을
         * 발생시켜 기동을 중단합니다.
         * 비밀번호 원문은 로그나 예외 메시지에 절대 노출하지 않습니다.
         *
         * @param adminInitialPassword 환경변수로 전달된 관리자 초기 비밀번호
         */
        public void validateProdAdminPassword(String adminInitialPassword) {
                java.util.List<String> activeProfiles = java.util.Arrays.asList(env.getActiveProfiles());
                if (!activeProfiles.contains("prod")) {
                        return;
                }
                String trimmed = adminInitialPassword == null ? "" : adminInitialPassword.trim();
                if (trimmed.length() < 8
                                || "admin".equalsIgnoreCase(trimmed)
                                || "admin123".equalsIgnoreCase(trimmed)
                                || "1234".equals(trimmed)
                                || "password".equalsIgnoreCase(trimmed)) {
                        throw new IllegalStateException("prod 환경에서는 안전한 ADMIN_INITIAL_PASSWORD 환경변수 설정이 필수입니다.");
                }
        }

        public void seedAndRepairData(String adminInitialPassword) {
                validateProdAdminPassword(adminInitialPassword);

                // Quick connection check to avoid log spam if env vars are missing
                try {
                        jdbcTemplate.queryForObject("SELECT 1", Integer.class);
                } catch (Exception e) {
                        log.error(
                                        ">>>> [SYSTEM INIT] [ABORTED] Database is unreachable. Please check your Environment Variables (SPRING_DATASOURCE_URL, etc.) in Space Settings.");
                        return;
                }

        log.info(">>>> [SYSTEM INIT] P2-1 mode: runtime ALTER TABLE & automatic seeding are disabled (managed by Flyway).");

        // 필수 초기 관리자 계정 생성/보정 가드만 유지 (prod ADMIN_INITIAL_PASSWORD Fail-Fast 검증 완료 상태)
        runIsolated("repairAdminAccount", () -> repairAdminAccount(adminInitialPassword));

        if (seedDummyData) {
            runIsolated("seedTestUsers", this::seedTestUsers);
            runIsolated("seedDummyProducts", this::seedDummyProducts);
            runIsolated("alignProductsAndClaimsData", this::alignProductsAndClaimsData);
            runIsolated("seedSampleBomMaterials", this::seedSampleBomMaterials);
            runIsolated("seedMasterProductBomsAndPlanningSets", this::seedMasterProductBomsAndPlanningSets);
        } else {
            log.info(">>>> [SYSTEM INIT] Skipping optional dummy data seeding (app.init.seed-dummy-data=false).");
        }

        log.info(">>>> [SYSTEM INIT] Essential admin guard completed.");
    }

        private void alignProductsAndClaimsData() {
                log.info(">>>> [SYSTEM INIT] Aligning products and claims data mapping...");
                try {
                        // 0. 브랜드 정보 누락 품목 처리 ('아누아' 브랜드 매핑)
                        Integer anuaBrandExists = jdbcTemplate.queryForObject(
                                        "SELECT COUNT(*) FROM brands WHERE name = '아누아'",
                                        Integer.class);
                        if (anuaBrandExists == null || anuaBrandExists == 0) {
                                jdbcTemplate.update(
                                                "INSERT INTO brands (name, type, created_at, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                                                "아누아", "화장품(스킨케어)");
                                log.info(">>>> [SYSTEM INIT] Seeded '아누아' brand.");
                        }
                        Long anuaId = jdbcTemplate.queryForObject("SELECT id FROM brands WHERE name = '아누아' LIMIT 1",
                                        Long.class);
                        if (anuaId != null) {
                                int brandUpdated = jdbcTemplate.update(
                                                "UPDATE products SET brand_id = ? WHERE brand_id IS NULL",
                                                anuaId);
                                log.info(">>>> [SYSTEM INIT] Updated {} products with missing brand to '아누아'.",
                                                brandUpdated);
                        }

                        // 1. 품목코드의 브랜드명, 제조사 정보 수정 적용
                        // products의 brand_id로 brands 테이블의 name을 조회하여, p.brand_name 등으로 변경하거나 null 처리를
                        // 복구
                        // products 엔티티에 직접적인 String manufacturer (Deprecated) 등이 있고 연관관계 엔티티(brand_id,
                        // manufacturer_id)가 있으므로 동기화
                        jdbcTemplate.execute(
                                        "UPDATE products " +
                                                        "SET manufacturer = (SELECT m.name FROM manufacturers m WHERE m.id = products.manufacturer_id) "
                                                        +
                                                        "WHERE manufacturer_id IS NOT NULL");

                        // 2. 클레임 정보의 품목코드 기준 제품명, 제조사 정보 동기화 (값이 실제로 변경된 경우만 갱신)
                        int updatedClaimsCount = jdbcTemplate.update(
                                        "UPDATE claims " +
                                                        "SET product_name = (SELECT p.product_name FROM products p WHERE p.item_code = claims.item_code AND (p.is_deleted = false OR p.is_deleted IS NULL) LIMIT 1), "
                                                        +
                                                        "    manufacturer = (SELECT m.name FROM manufacturers m JOIN products p ON p.manufacturer_id = m.id WHERE p.item_code = claims.item_code AND (p.is_deleted = false OR p.is_deleted IS NULL) LIMIT 1) "
                                                        +
                                                        "WHERE EXISTS (SELECT 1 FROM products p WHERE p.item_code = claims.item_code AND (p.is_deleted = false OR p.is_deleted IS NULL)) "
                                                        +
                                                        "  AND (claims.product_name IS DISTINCT FROM (SELECT p.product_name FROM products p WHERE p.item_code = claims.item_code AND (p.is_deleted = false OR p.is_deleted IS NULL) LIMIT 1) "
                                                        +
                                                        "   OR claims.manufacturer IS DISTINCT FROM (SELECT m.name FROM manufacturers m JOIN products p ON p.manufacturer_id = m.id WHERE p.item_code = claims.item_code AND (p.is_deleted = false OR p.is_deleted IS NULL) LIMIT 1))");
                        log.info(">>>> [SYSTEM INIT] Claim alignment completed. Updated {} changed claims.",
                                        updatedClaimsCount);

                        // 3. 클레임 품목코드 중 등록되어 있지 않은(products 테이블에 매핑되지 않는) 클레임은 논리 또는 물리 삭제 처리
                        // soft delete (is_deleted = true) 규칙 적용
                        int deletedCount = jdbcTemplate.update(
                                        "UPDATE claims SET is_deleted = true, deleted_at = CURRENT_TIMESTAMP " +
                                                        "WHERE NOT EXISTS (SELECT 1 FROM products p WHERE p.item_code = claims.item_code AND (p.is_deleted = false OR p.is_deleted IS NULL))");
                        log.info(">>>> [SYSTEM INIT] Claim alignment completed. Soft-deleted {} claims without valid product code.",
                                        deletedCount);
                } catch (Exception e) {
                        log.error(">>>> [SYSTEM INIT] [ERROR] Failed to align products/claims: {}", e.getMessage(), e);
                }
        }

        private void appendChannelSuffixToProductNames() {
                log.info(
                                ">>>> [SYSTEM INIT] Assigning random channels to unmapped products & appending channel code suffix (_채널명) to product names...");
                try {
                        // 0. 채널 연결이 전혀 없는 품목에 대해 등록된 유통채널(sales_channels) 중 1개를 자동으로 랜덤 할당
                        int unmappedSeeded = jdbcTemplate.update(
                                        "INSERT INTO product_sales_channels (product_id, channel_id) " +
                                                        "SELECT p.id, (SELECT sc.id FROM sales_channels sc WHERE sc.active = true ORDER BY sc.id ASC LIMIT 1) "
                                                        +
                                                        "FROM products p " +
                                                        "WHERE NOT EXISTS (SELECT 1 FROM product_sales_channels psc WHERE psc.product_id = p.id)");
                        log.info(">>>> [SYSTEM INIT] Assigned default channel to {} unmapped products.",
                                        unmappedSeeded);

                        // 1. 매핑된 sales_channels가 있는 제품들에 대해 product_name에 '_채널코드' 접미사 결합 (없는 경우만)
                        int updatedMapped = jdbcTemplate.update(
                                        "UPDATE products " +
                                                        "SET product_name = product_name || '_' || COALESCE((" +
                                                        "  SELECT sc.channel_code FROM product_sales_channels psc JOIN sales_channels sc ON psc.channel_id = sc.id WHERE psc.product_id = products.id AND sc.channel_code IS NOT NULL AND TRIM(sc.channel_code) != '' LIMIT 1"
                                                        +
                                                        "), 'GENERAL') " +
                                                        "WHERE product_name IS NOT NULL AND TRIM(product_name) != '' " +
                                                        "  AND EXISTS (SELECT 1 FROM product_sales_channels psc JOIN sales_channels sc ON psc.channel_id = sc.id WHERE psc.product_id = products.id) "
                                                        +
                                                        "  AND POSITION('_' IN product_name) = 0");
                        log.info(">>>> [SYSTEM INIT] Updated {} mapped products with channel suffix.", updatedMapped);

                        // 2. 클레임 정보의 product_name도 동일하게 동기화 갱신
                        int updatedClaims = jdbcTemplate.update(
                                        "UPDATE claims " +
                                                        "SET product_name = (SELECT p.product_name FROM products p WHERE p.item_code = claims.item_code AND (p.is_deleted = false OR p.is_deleted IS NULL) LIMIT 1) "
                                                        +
                                                        "WHERE EXISTS (SELECT 1 FROM products p WHERE p.item_code = claims.item_code AND (p.is_deleted = false OR p.is_deleted IS NULL)) "
                                                        +
                                                        "  AND claims.product_name IS DISTINCT FROM (SELECT p.product_name FROM products p WHERE p.item_code = claims.item_code AND (p.is_deleted = false OR p.is_deleted IS NULL) LIMIT 1)");
                        log.info(">>>> [SYSTEM INIT] Synchronized {} claim product names with updated product names.",
                                        updatedClaims);
                } catch (Exception e) {
                        log.error(">>>> [SYSTEM INIT] [ERROR] Failed to append channel suffix to product names: {}",
                                        e.getMessage(),
                                        e);
                }
        }

        private void repairAdminAccount(String adminInitialPassword) {
                validateProdAdminPassword(adminInitialPassword);

                java.util.List<String> activeProfiles = java.util.Arrays.asList(env.getActiveProfiles());
                java.util.List<String> defaultProfiles = java.util.Arrays.asList(env.getDefaultProfiles());
                boolean isLocal = activeProfiles.contains("local") || activeProfiles.contains("dev") ||
                                activeProfiles.contains("default") ||
                                defaultProfiles.contains("local") || defaultProfiles.contains("dev");

                // [보안 P1-6] 기본 비밀번호("admin") fallback 제거.
                // 명시적인 ADMIN_INITIAL_PASSWORD 환경변수가 주어진 경우에만 비밀번호를 설정/갱신한다.
                final String explicitPassword = (adminInitialPassword != null && !adminInitialPassword.trim().isEmpty())
                                ? adminInitialPassword.trim()
                                : null;

                userRepository.findByUsername("admin").ifPresentOrElse(admin -> {
                        boolean changed = false;
                        if (admin.getName() == null || admin.getName().isEmpty()) {
                                admin.setName("\uC2DC\uC2A4\uD15C \uAD00\uB9AC\uC790");
                                changed = true;
                        }
                        if (admin.getCompanyName() == null || admin.getCompanyName().isEmpty()) {
                                admin.setCompanyName("\uB354\uD30C\uC6B4\uB354\uC988");
                                changed = true;
                        }
                        if (admin.getRole() == null || !admin.getRole().equals("ROLE_ADMIN")) {
                                admin.setRole("ROLE_ADMIN");
                                changed = true;
                        }
                        // 최상위 관리자 계정은 항상 활성화 및 잠금 해제 보장
                        if (!admin.isEnabled()) {
                                admin.setEnabled(true);
                                changed = true;
                        }
                        if (admin.isLocked()) {
                                admin.setLocked(false);
                                changed = true;
                                log.info(">>>> [SYSTEM INIT] Unlocked locked admin account.");
                        }
                        if (admin.getFailedAttempts() > 0) {
                                admin.setFailedAttempts(0);
                                changed = true;
                        }

                        if (explicitPassword != null) {
                                admin.setPassword(passwordEncoder.encode(explicitPassword));
                                changed = true;
                                log.info(">>>> [SYSTEM INIT] Synchronized admin password with ADMIN_INITIAL_PASSWORD.");
                        }

                        if (changed) {
                                userRepository.saveAndFlush(admin);
                                log.info(">>>> [SYSTEM INIT] Admin account repaired and synchronized.");
                        } else {
                                log.info(">>>> [SYSTEM INIT] Admin account verified.");
                        }
                }, () -> {
                        if (explicitPassword == null) {
                                log.warn(">>>> [SYSTEM INIT] [SECURITY] Skipping admin account creation because ADMIN_INITIAL_PASSWORD is not set.");
                                return;
                        }
                        userRepository.saveAndFlush(User.builder()
                                        .username("admin")
                                        .password(passwordEncoder.encode(explicitPassword))
                                        .name("\uC2DC\uC2A4\uD15C \uAD00\uB9AC\uC790")
                                        .companyName("\uB354\uD30C\uC6B4\uB354\uC988")
                                        .role("ROLE_ADMIN")
                                        .enabled(true)
                                        .locked(false)
                                        .failedAttempts(0)
                                        .build());
                        log.info(">>>> [SYSTEM INIT] Initial Admin created from ADMIN_INITIAL_PASSWORD.");
                });
        }

        /**
         * 시스템 기본 역할(관리자, 책임판매관리자, 품질, 영업, 제조사, 일반, 디바이스)의 메뉴 및 세부 권한을 시딩·복구합니다.
         * 이미 권한이 설정된 기존 역할은 덮어쓰지 않고 보존합니다.
         */
        public void seedAndRepairRoles() {
                String allActions = "[\"VIEW\",\"EDIT\",\"DELETE\"]";
                String viewOnly = "[\"VIEW\"]";

                String eqmsAll = ",\"medicalDevices\":" + allActions + ",\"sopManual\":" + allActions
                                + ",\"regulatoryGuide\":"
                                + allActions
                                + ",\"controlledDocuments\":" + allActions + ",\"trainingManagement\":" + allActions
                                + ",\"riskManagement\":" + allActions + ",\"designControls\":" + allActions
                                + ",\"changeControl\":" + allActions + ",\"supplierManagement\":" + allActions
                                + ",\"traceabilityManagement\":" + allActions + ",\"ncrManagement\":" + allActions
                                + ",\"complaintSafetyManagement\":" + allActions + ",\"capaManagement\":" + allActions
                                + ",\"vigilanceRecallManagement\":" + allActions + ",\"facilityManagement\":"
                                + allActions
                                + ",\"internalAuditManagement\":" + allActions + ",\"officialRecords\":" + allActions
                                + ",\"csvValidation\":" + allActions;

                String adminJson = "{\"dashboard\":" + viewOnly + ",\"users\":" + allActions + ",\"logs\":" + viewOnly
                                + ",\"roles\":" + allActions + ",\"brands\":" + allActions + ",\"manufacturers\":"
                                + allActions
                                + ",\"salesChannels\":" + allActions + ",\"products\":" + allActions + ",\"bomMaster\":"
                                + allActions
                                + ",\"bomCategories\":" + allActions + ",\"packagingTemplates\":" + allActions
                                + ",\"quality\":" + allActions + ",\"releaseRecord\":" + allActions + ",\"claims\":"
                                + allActions + ",\"claimDashboard\":" + viewOnly + ",\"ingredientCompliance\":"
                                + allActions
                                + ",\"qualityPhotoAudit\":" + allActions + ",\"announcements\":" + allActions
                                + ",\"announcementCategories\":" + allActions
                                + ",\"notifications\":" + allActions + eqmsAll + "}";
                String generalApprovalMenus = ",\"approvalPending\":[\"VIEW\",\"EDIT\"],\"approvalSubmitted\":[\"VIEW\",\"EDIT\"],\"approvalInProgress\":[\"VIEW\",\"EDIT\"],\"approvalCompleted\":[\"VIEW\",\"EDIT\"],\"approvalRejected\":[\"VIEW\",\"EDIT\"],\"approvalReference\":[\"VIEW\",\"EDIT\"],\"approvalHistory\":[\"VIEW\",\"EDIT\"]";
                String qualityJson = "{\"dashboard\":" + viewOnly + ",\"products\":" + viewOnly + ",\"quality\":"
                                + allActions
                                + ",\"releaseRecord\":" + allActions + ",\"claims\":" + allActions
                                + ",\"claimDashboard\":" + viewOnly
                                + ",\"ingredientCompliance\":" + allActions + ",\"qualityPhotoAudit\":" + allActions
                                + ",\"announcements\":" + viewOnly + ",\"announcementCategories\":" + viewOnly
                                + ",\"notifications\":" + allActions + generalApprovalMenus + eqmsAll + "}";
                String salesJson = "{\"dashboard\":" + viewOnly + ",\"products\":" + viewOnly + ",\"quality\":"
                                + viewOnly
                                + ",\"claims\":" + viewOnly + ",\"claimDashboard\":" + viewOnly + ",\"announcements\":"
                                + viewOnly
                                + ",\"notifications\":" + viewOnly + "}";
                String mfrJson = "{\"dashboard\":" + viewOnly + ",\"quality\":[\"VIEW\",\"EDIT\"],\"claims\":"
                                + viewOnly
                                + ",\"qualityPhotoAudit\":[\"VIEW\",\"EDIT\"],\"announcements\":" + viewOnly
                                + ",\"notifications\":" + allActions + "}";
                String respSalesApprovalAndPackaging = ",\"approvalPending\":[\"VIEW\",\"EDIT\"],\"approvalSubmitted\":[\"VIEW\",\"EDIT\"],\"approvalInProgress\":[\"VIEW\",\"EDIT\"],\"approvalCompleted\":[\"VIEW\",\"EDIT\"],\"approvalRejected\":[\"VIEW\",\"EDIT\"],\"approvalReference\":[\"VIEW\",\"EDIT\"],\"approvalHistory\":[\"VIEW\",\"EDIT\"],\"packagingTemplates\":[\"VIEW\",\"EDIT\"],\"spaceRatioCalculator\":[\"VIEW\",\"EDIT\"],\"outboxCalculator\":[\"VIEW\",\"EDIT\"]";
                String respSalesJson = "{\"dashboard\":" + viewOnly + ",\"users\":" + allActions + ",\"brands\":"
                                + allActions
                                + ",\"manufacturers\":" + allActions + ",\"salesChannels\":" + allActions
                                + ",\"products\":"
                                + allActions + ",\"quality\":" + allActions + ",\"releaseRecord\":" + allActions
                                + ",\"claims\":"
                                + allActions + ",\"claimDashboard\":" + viewOnly + ",\"qualityPhotoAudit\":"
                                + allActions
                                + ",\"announcements\":" + allActions + ",\"announcementCategories\":" + allActions
                                + ",\"notifications\":" + allActions + respSalesApprovalAndPackaging + eqmsAll + "}";

                String adminPerms = "[\"AUDIT_DISCLOSE_MANAGE\",\"PRODUCT_DISCLOSE_MANAGE\",\"PRODUCT_MASTER_MANAGE\",\"DASHBOARD_QUALITY_VIEW\",\"DASHBOARD_SALES_VIEW\",\"SENSITIVE_DATA_VIEW\",\"PRODUCT_PACKAGING_VIEW\",\"INGREDIENT_SAFETY_VIEW\",\"ANNOUNCEMENT_ALL_VIEW\"]";
                String qualityPerms = "[\"AUDIT_DISCLOSE_MANAGE\",\"PRODUCT_DISCLOSE_MANAGE\",\"PRODUCT_MASTER_MANAGE\",\"DASHBOARD_QUALITY_VIEW\",\"SENSITIVE_DATA_VIEW\",\"PRODUCT_PACKAGING_VIEW\",\"INGREDIENT_SAFETY_VIEW\",\"ANNOUNCEMENT_ALL_VIEW\"]";
                String respSalesPerms = "[\"PRODUCT_MASTER_MANAGE\",\"DASHBOARD_SALES_VIEW\",\"PRODUCT_PACKAGING_VIEW\",\"INGREDIENT_SAFETY_VIEW\",\"ANNOUNCEMENT_ALL_VIEW\"]";

                String deviceJson = "{\"dashboard\":" + viewOnly + ",\"products\":" + viewOnly
                                + ",\"announcements\":" + viewOnly + ",\"notifications\":" + allActions + eqmsAll + "}";
                String devicePerms = "[\"DASHBOARD_QUALITY_VIEW\",\"PRODUCT_PACKAGING_VIEW\",\"ANNOUNCEMENT_ALL_VIEW\"]";

                updateOrInsertRole("ROLE_ADMIN", "시스템 관리자", "전체 시스템 관리 권한", adminJson, adminPerms);
                updateOrInsertRole("ROLE_RESPONSIBLE_SALES", "화장품책임판매관리자", "영업 및 사용자 관리 권한", respSalesJson,
                                respSalesPerms);
                updateOrInsertRole("ROLE_QUALITY", "품질 담당자", "입고 검사 및 판정 권한", qualityJson, qualityPerms);
                updateOrInsertRole("ROLE_SALES", "영업담당자", "데이터 조회 전용", salesJson, "[\"DASHBOARD_SALES_VIEW\"]");
                updateOrInsertRole("ROLE_MANUFACTURER", "제조사 담당자", "제조사 데이터 입력 권한", mfrJson, "[]");
                updateOrInsertRole("ROLE_USER", "일반 사용자", "기본 대시보드 시청",
                                "{\"dashboard\":[\"VIEW\"],\"announcements\":[\"VIEW\"],\"notifications\":[\"VIEW\"]}",
                                "[]");
                updateOrInsertRole("ROLE_DEVICE", "디바이스 담당자", "의료기기 QMS 및 설계/생산 검증 전담 권한", deviceJson, devicePerms);
        }

        private void updateOrInsertRole(String key, String name, String desc, String menuJson, String permsJson) {
                Integer exists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM roles WHERE role_key = ?",
                                Integer.class,
                                key);
                if (exists == null || exists == 0) {
                        jdbcTemplate.update(
                                        "INSERT INTO roles (role_key, display_name, description, is_system_role, allowed_menus, allowed_permissions) VALUES (?, ?, ?, ?, ?, ?)",
                                        key, name, desc, true, menuJson, permsJson);
                } else {
                        // [권한 영구 보존] 사용자가 수정한 권한 설정을 강제 덮어쓰지 않고 영구 보존 (NULL 또는 빈 값인 경우에만 기본값 채움)
                        jdbcTemplate.update(
                                        "UPDATE roles SET allowed_menus = COALESCE(NULLIF(allowed_menus, ''), ?), allowed_permissions = COALESCE(NULLIF(allowed_permissions, ''), ?) WHERE role_key = ? AND (allowed_menus IS NULL OR allowed_menus = '' OR allowed_permissions IS NULL OR allowed_permissions = '')",
                                        menuJson, permsJson, key);
                }
        }

        private void migrateProductImages() {
                try {
                        jdbcTemplate.execute(
                                        "INSERT INTO product_images (product_id, image_path) SELECT id, image_path FROM products WHERE image_path IS NOT NULL AND image_path <> '' AND NOT EXISTS (SELECT 1 FROM product_images WHERE product_images.product_id = products.id)");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] Image migration check skipped.");
                }
        }

        private void seedAndRepairDashboardLayouts() {
                String adminWidgets = "[\"WIDGET_ANNOUNCEMENTS\",\"WIDGET_NEW_PRODUCTS\",\"WIDGET_PENDING_USERS\",\"WIDGET_AUDIT_LOGS\",\"WIDGET_QUALITY_INBOUNDS\",\"WIDGET_PENDING_DIMENSIONS\",\"WIDGET_CONFIRMED_DIMENSIONS\",\"WIDGET_RECENT_CLAIMS\",\"WIDGET_MFR_COMPLETED_CLAIMS\",\"WIDGET_AUDIT_REVIEW\",\"WIDGET_AUDIT_PROGRESS\"]";
                String qualityWidgets = "[\"WIDGET_ANNOUNCEMENTS\",\"WIDGET_NEW_PRODUCTS\",\"WIDGET_QUALITY_INBOUNDS\",\"WIDGET_PENDING_DIMENSIONS\",\"WIDGET_CONFIRMED_DIMENSIONS\",\"WIDGET_RECENT_CLAIMS\",\"WIDGET_AUDIT_REVIEW\",\"WIDGET_AUDIT_PROGRESS\"]";
                String salesWidgets = "[\"WIDGET_ANNOUNCEMENTS\",\"WIDGET_NEW_PRODUCTS\",\"WIDGET_CONFIRMED_DIMENSIONS\",\"WIDGET_RECENT_CLAIMS\",\"WIDGET_MFR_COMPLETED_CLAIMS\"]";
                String mfrWidgets = "[\"WIDGET_ANNOUNCEMENTS\",\"WIDGET_QUALITY_INBOUNDS\",\"WIDGET_RECENT_CLAIMS\",\"WIDGET_AUDIT_PROGRESS\"]";

                updateOrInsertLayout("관리자 기본", adminWidgets, "ROLE_ADMIN");
                updateOrInsertLayout("품질팀 기본", qualityWidgets, "ROLE_QUALITY");
                updateOrInsertLayout("영업팀 기본", salesWidgets, "ROLE_SALES");
                updateOrInsertLayout("제조사 기본", mfrWidgets, "ROLE_MANUFACTURER");
        }

        private void updateOrInsertLayout(String name, String widgets, String roleKey) {
                Integer exists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dashboard_layouts WHERE name = ?",
                                Integer.class, name);
                if (exists == null || exists == 0) {
                        jdbcTemplate.update("INSERT INTO dashboard_layouts (name, widget_config) VALUES (?, ?)", name,
                                        widgets);
                } else {
                        jdbcTemplate.update("UPDATE dashboard_layouts SET widget_config = ? WHERE name = ?", widgets,
                                        name);
                }

                // Ensure role is linked to layout if not already
                jdbcTemplate.update(
                                "UPDATE roles SET dashboard_layout_id = (SELECT id FROM dashboard_layouts WHERE name = ?) WHERE role_key = ? AND (dashboard_layout_id IS NULL)",
                                name, roleKey);
        }

        private void seedTestUsers() {
                java.util.List<String> activeProfiles = java.util.Arrays.asList(env.getActiveProfiles());
                if (activeProfiles.contains("prod")) {
                        log.info(">>>> [SYSTEM INIT] Skipping test user seeding in prod profile.");
                        return;
                }

                createIfMissing("qc", "품질담당", "더파운더즈", "ROLE_QUALITY");
                createIfMissing("qa", "QA담당", "더파운더즈", "ROLE_QUALITY");
                createIfMissing("ko", "공장장", "한국콜마", "ROLE_MANUFACTURER");

                // Ensure test users have email and department set for notification &
                // announcement preview
                jdbcTemplate.update(
                                "UPDATE users SET email = 'admin@thefounders.co.kr', department = '관리팀' WHERE username = 'admin' AND (email IS NULL OR email = '')");
                jdbcTemplate.update(
                                "UPDATE users SET email = 'qc@thefounders.co.kr', department = '품질팀' WHERE username = 'qc' AND (email IS NULL OR email = '')");
                jdbcTemplate.update(
                                "UPDATE users SET email = 'qa@thefounders.co.kr', department = 'QA팀' WHERE username = 'qa' AND (email IS NULL OR email = '')");
                jdbcTemplate.update(
                                "UPDATE users SET email = 'kolmar_plant@kolmar.co.kr', company_name = '한국콜마', department = '생산관리팀' WHERE username = 'ko' AND (email IS NULL OR email = '')");
                jdbcTemplate.update("UPDATE users SET company_name = '한국콜마' WHERE username = 'ko'");

                log.info(">>>> [SYSTEM INIT] Test users verified/seeded.");
        }

        private void createIfMissing(String username, String name, String company, String role) {
                String perUserKey = "SEED_" + username.toUpperCase() + "_PASSWORD";
                String seedPassword = env.getProperty(perUserKey);
                if (seedPassword == null || seedPassword.trim().isEmpty()) {
                        seedPassword = env.getProperty("SEED_TEST_USER_PASSWORD");
                }
                if (seedPassword == null || seedPassword.trim().isEmpty()) {
                        log.info(">>>> [SYSTEM INIT] Skipping seed user '{}' (no env password configured).", username);
                        return;
                }
                final String effectiveSeedPassword = seedPassword.trim();

                userRepository.findByUsername(username).ifPresentOrElse(user -> {
                        boolean updated = false;
                        if (user.isLocked()) {
                                user.setLocked(false);
                                updated = true;
                        }
                        if (user.getFailedAttempts() > 0) {
                                user.setFailedAttempts(0);
                                updated = true;
                        }
                        if (!user.isEnabled()) {
                                user.setEnabled(true);
                                updated = true;
                        }
                        if (Boolean.TRUE.equals(user.getPasswordResetRequired())) {
                                user.setPasswordResetRequired(false);
                                updated = true;
                        }
                        user.setPassword(passwordEncoder.encode(effectiveSeedPassword));
                        updated = true;
                        if (updated) {
                                userRepository.save(user);
                                log.info(">>>> [SYSTEM INIT] Unlocked and refreshed test user '{}'.", username);
                        }
                }, () -> {
                        userRepository.save(User.builder()
                                        .username(username)
                                        .password(passwordEncoder.encode(effectiveSeedPassword))
                                        .name(name)
                                        .companyName(company)
                                        .role(role)
                                        .enabled(true)
                                        .locked(false)
                                        .failedAttempts(0)
                                        .passwordResetRequired(false)
                                        .build());
                });
        }

        private void seedAndRepairPageGuides() {
                log.info(">>>> [SYSTEM INIT] Seeding & Repairing Page Guides...");

                // 1. 모니터링 메뉴군
                insertOrUpdateGuide("dashboard", "📊 QMS 통합 대시보드 사용 설명서",
                                "[{\"subtitle\":\"실시간 품질 지표 모니터링\", \"content\":\"대시보드에서는 오늘 기준의 입고 검사 현황, 클레임 통계, 불합격률 등 핵심 품질 지표를 실시간 그래프와 요약 카드로 한눈에 파악할 수 있습니다.\"}, {\"subtitle\":\"권한별 레이아웃 위젯 설정\", \"content\":\"로그인한 사용자의 역할 권한에 따라 위젯 배치가 자동으로 맞춤 설정됩니다. 주요 현황을 클릭하면 해당 정밀 모듈로 즉시 이동할 수 있습니다.\"}]");
                insertOrUpdateGuide("announcements", "📢 공지사항 및 품질 전파 가이드",
                                "[{\"subtitle\":\"중요 품질 공지 등록\", \"content\":\"협력 제조사나 사내 품질 담당자들에게 품질 정보, 규제 변동 고시 등의 공지글을 올립니다.\"}, {\"subtitle\":\"공람 이력 추적\", \"content\":\"상세보기 페이지 하단에서 어떤 사용자가 언제 이 공지를 열어보고 확인(공람) 완료했는지 실시간 수집 및 현황 확인이 가능합니다.\"}]");
                insertOrUpdateGuide("notifications", "🔔 품질 통합 알림함 사용법",
                                "[{\"subtitle\":\"통합 알림 수신\", \"content\":\"새로운 클레임 발생, 생산감리 피드백(승인/반려), 결재 처리 알림 등이 실시간으로 보관됩니다.\"}, {\"subtitle\":\"상태 변경 및 바로가기\", \"content\":\"알림 행을 클릭하면 해당 문서를 즉시 열어볼 수 있는 경로로 이동하며, 개별 또는 전체 읽음 처리를 수행할 수 있습니다.\"}]");

                // 2. 시스템 관리 메뉴군
                insertOrUpdateGuide("users", "👥 QMS 사용자 계정 및 권한 제어",
                                "[{\"subtitle\":\"가입 요청 계정 승인\", \"content\":\"신규 가입한 사내 및 파트너사의 회사명, 부서, 직책을 확인한 뒤 정당한 승인(Approve) 절차를 거쳐 활성화 처리합니다.\"}, {\"subtitle\":\"보안 계정 잠금 해제\", \"content\":\"비밀번호 5회 연속 오입력 등으로 보안 잠금 처리된 계정의 상태를 복구하거나, 임시 비밀번호를 발급할 수 있습니다.\"}]");
                insertOrUpdateGuide("logs", "👥 시스템 감사 로그(Audit Trail) 활용",
                                "[{\"subtitle\":\"데이터 변경 이력 모니터링\", \"content\":\"데이터 정합성 및 보안을 위해 누가, 언제, 어떤 데이터(제품, 클레임 등)를 변경했는지 변경 유형(CREATE, UPDATE, DELETE)별로 보관합니다.\"}, {\"subtitle\":\"이전값과 이후값 상세 비교\", \"content\":\"상세 모달을 통해 변경 이전 스냅샷과 변경 이후 스냅샷의 JSON 필드를 상세 대조하여 데이터 추적이 가능합니다.\"}]");
                insertOrUpdateGuide("roles", "🔐 역할별 세부 메뉴 권한 구성",
                                "[{\"subtitle\":\"메뉴 및 기능별 권한 맵 설정\", \"content\":\"각 권한 역할(ADMIN, QUALITY, MANUFACTURER)에 접근 허용할 ALLOWED_MENUS 및 읽기/쓰기/삭제 제어 옵션을 JSON 배열로 관리합니다.\"}, {\"subtitle\":\"대시보드 레이아웃 연결\", \"content\":\"해당 직군이 로그인 시 최초 노출될 대시보드 빌더 템플릿 틀을 매핑하여 기본값으로 설정합니다.\"}]");
                insertOrUpdateGuide("guideManagement", "📖 가이드 마스터 및 도움말 관리",
                                "[{\"subtitle\":\"사용자 설명서 동적 배포\", \"content\":\"화면별로 나타나는 물음표(?) 도움말 데이터를 마스터 테이블에서 실시간 편집하여 전 사용자에게 원클릭 배포합니다.\"}, {\"subtitle\":\"안내 섹션 유연한 구성\", \"content\":\"각 도움말 내부에 서브 타이틀과 세부 내용을 가진 섹션을 무제한 추가 및 순서 조정할 수 있어, 시스템 가이드를 항상 최신화합니다.\"}]");
                insertOrUpdateGuide("dashboardMgmt", "🎨 대시보드 템플릿 빌더 가이드",
                                "[{\"subtitle\":\"맞춤형 대시보드 위젯 배치\", \"content\":\"클레임 점유율, 감리 진행 상황 등 시스템에 제공되는 10여 종의 분석 위젯 중 적합한 것들을 선택 조합하여 신규 템플릿을 생성합니다.\"}]");
                insertOrUpdateGuide("trashBin", "🗑️ 통합 휴지통(Soft Delete) 관리자 매뉴얼",
                                "[{\"subtitle\":\"소프트 딜리트 보관 및 무결성 유지\", \"content\":\"데이터 영속성을 위해 물리적으로 정보를 즉시 삭제하지 않고 is_deleted 플래그가 세팅되어 휴지통에 보관됩니다.\"}, {\"subtitle\":\"원클릭 정합성 복구\", \"content\":\"실수로 삭제한 제품 마스터나 클레임 정보 등을 외래키 제약조건 오류 없이 정합성을 완벽하게 유지하여 안전하게 복원합니다.\"}]");
                insertOrUpdateGuide("accessLogs", "📊 상세 페이지 접속 로그 통계",
                                "[{\"subtitle\":\"사용자 이동 경로 추적\", \"content\":\"사용자가 어떤 화면에서 몇 초간 체류했는지, 어떤 IP 및 웹 브라우저 환경에서 페이지 이동을 일으켰는지 접속 시간 순으로 기록합니다.\"}]");
                insertOrUpdateGuide("bugReports", "🐞 시스템 자동 버그 리포트 관리",
                                "[{\"subtitle\":\"런타임 및 네트워크 에러 수집\", \"content\":\"사용자 화면에서 자바스크립트 런타임 오류나 API 500 예외가 발생할 때 전송된 상세 에러 스택, 매개변수 스냅샷을 분석합니다.\"}]");
                insertOrUpdateGuide("mailTemplates", "✉️ 메일 발송 템플릿 구성 안내",
                                "[{\"subtitle\":\"품질 이벤트 알림 메일 양식\", \"content\":\"클레임 신규 발생 통보 등 상황별 이메일 내용과 치환 예약어(예: ${claimNumber})를 정의하여 자동 발송 품질을 제어합니다.\"}]");

                // 3. 제품 관리 메뉴군
                insertOrUpdateGuide("products", "📦 제품코드 마스터 상세 가이드",
                                "[{\"subtitle\":\"제품 체적(Dimensions) 정보 확정\", \"content\":\"최초 등록 시 가안 상태인 물류 체적(가로, 세로, 높이, 무게 등) 정보에 대해, 완제품 실측 후 반드시 확정 상태로 변환해야 물류비가 정상 집계됩니다.\"}, {\"subtitle\":\"원부자재 및 성분 정보 관리\", \"content\":\"각 완제품의 품목 상세에 성분표와 원료 규격을 정확히 입력해 규제 준수 필터링을 활성화할 수 있습니다.\"}]");
                insertOrUpdateGuide("brands", "🏷️ 브랜드 마스터 관리자 지침",
                                "[{\"subtitle\":\"브랜드 표준 유형 분류\", \"content\":\"화장품(스킨케어), 화장품(헤어케어), 공산품, 반려동물(사료), 기타로 엄격하게 브랜드를 구분하여 일치성을 유지합니다.\"}, {\"subtitle\":\"브랜드 수정 및 제품 전파\", \"content\":\"RDBMS 연관 관계에 의해 특정 브랜드명이 변경되면, 해당 브랜드를 외래키로 참조하는 모든 완제품들의 브랜드 정보가 일제히 자동 갱신됩니다.\"}]");
                insertOrUpdateGuide("ingredientCompliance", "🧪 식약처 고시 및 성분 규제 안전 검사",
                                "[{\"subtitle\":\"금지/한도 원료 크롤링 대조\", \"content\":\"식약처 고시 금지 성분 및 함량 한도 성분 정보를 시스템 크롤러 데이터베이스와 매칭하여, 개발 중인 처방의 규제 위반 여부를 실시간 사전 스캔합니다.\"}]");
                insertOrUpdateGuide("bomMaster", "📄 제품 BOM 원부자재 명세서 매칭",
                                "[{\"subtitle\":\"레시피 함량 정합성 검토\", \"content\":\"완제품 1개당 소요되는 원료들의 투입 함량 및 배합 백분율이 100%에 수렴하는지 배합 한도를 정밀 대조 및 계산합니다.\"}]");
                insertOrUpdateGuide("bomCategories", "🧪 BOM 원료 및 부자재 분류 체계",
                                "[{\"subtitle\":\"자재 속성 계층 구성\", \"content\":\"화학 원료, 기능성 파우더, 용기, 라벨 등 BOM에 매핑할 원부자재 분류 카테고리를 체계화합니다.\"}]");

                // 4. 협력업체 관리 메뉴군
                insertOrUpdateGuide("manufacturers", "🏭 제조사 및 OEM/ODM 협력사 관리",
                                "[{\"subtitle\":\"제조 공장 사양서 영속화\", \"content\":\"제조 시설의 주소, 설비 캐파(CAPA), 보유 품질 인증(CGMP, ISO 등) 등 핵심 공장 사양 정보를 마스터로 통합 보존합니다.\"}]");
                insertOrUpdateGuide("manufacturerCategories", "🏭 협력사 생산 특성 분류 마스터",
                                "[{\"subtitle\":\"공장 전문 영역 세분화\", \"content\":\"스킨케어 제조, 기초색조 제조, 튜브 충전 전문 등 제조 협력사들의 생산 공정별 카테고리를 라벨링하여 관리합니다.\"}]");
                insertOrUpdateGuide("salesChannels", "🏪 유통 채널 및 판매처 관리",
                                "[{\"subtitle\":\"제품 유통 판매처 연동\", \"content\":\"올리브영, 다이소, 롭스 등 각 완제품이 실제로 정식 유통되어 나가는 최종 판매망 목록을 RDBMS 채널로 매핑합니다.\"}]");

                // 5. Audit 관리 메뉴군
                insertOrUpdateGuide("manufacturerAudits", "📝 협력사 품질 정기 Audit 관리",
                                "[{\"subtitle\":\"현장 평가 및 실사 수립\", \"content\":\"제조 공장의 품질 위생 등급 향상을 위한 Audit 평가 일정을 등록하고, 평가원 매핑 및 진행 상태(대기, 평가중, 완료)를 제어합니다.\"}]");
                insertOrUpdateGuide("manufacturerAuditDashboard", "📊 제조사 Audit 품질 등급 분석",
                                "[{\"subtitle\":\"평가 등급 분포 분석\", \"content\":\"최근 치러진 공장별 Audit 점수를 통계 지표로 가공하여, 협력사의 강점과 취약 공정을 한눈에 비교 분석할 수 있습니다.\"}]");
                insertOrUpdateGuide("manufacturerAuditItems", "📋 Audit 체크리스트 표준 세부 문항",
                                "[{\"subtitle\":\"위생/원부자재 보관 정밀 문항\", \"content\":\"Audit 평가 시 실무진이 대조할 점검 항목(예: 원료실 온도, 방충 방제 등)과 항목별 중요 가중치를 부여합니다.\"}]");

                // 6. 품질 및 생산감리 메뉴군
                insertOrUpdateGuide("qualityPhotoAudit", "📸 신제품 생산감리 프로세스",
                                "[{\"subtitle\":\"공정별 생산 사진 실시간 확인\", \"content\":\"신제품 최초 생산 시, 제조사 현장 담당자가 현장 상황(배합, 칭량, 완포장) 사진을 촬영하여 시스템에 제출하는 프로세스입니다.\"}, {\"subtitle\":\"품질팀 피드백 및 변경 이력\", \"content\":\"품질팀은 사진 해상도와 라벨 부착 규격을 상세 검토하여 즉시 승인(Approve) 또는 반려(Reject) 피드백을 전달할 수 있습니다.\"}]");
                insertOrUpdateGuide("packagingTemplates", "📄 포장재 표준 사양서 템플릿",
                                "[{\"subtitle\":\"박스/라벨 설계도 표준화\", \"content\":\"단상자, 용기 실크 인쇄, 아웃박스 등 사양서 양식을 미리 생성하고, 일관된 레이아웃으로 도면과 스펙 정보를 작성하도록 강제합니다.\"}]");
                insertOrUpdateGuide("quality", "🧪 원재료 입고 품질 및 COA 검사",
                                "[{\"subtitle\":\"시험성적서(COA) 정밀 대조\", \"content\":\"제조사로부터 제출된 시험성적서 PDF 파일 내용이 본사 내부 스펙 기준에 완전 일치하는지 정합성을 대조한 후 합격/불합격을 최종 승인합니다.\"}]");
                insertOrUpdateGuide("releaseRecord", "🚚 제품 최종 유통 출시 승인서",
                                "[{\"subtitle\":\"전 공정 품질 승인 여부 스캔\", \"content\":\"성분 준수 적합, 포장재 승인 완료, COA 품질 적격 승인이 모두 확인된 최종 벌크에 대해서만 시장 출시 허가를 부여합니다.\"}]");

                // 7. 클레임 관리 메뉴군
                insertOrUpdateGuide("claims", "⚠️ 고객 품질 클레임 접수 및 분석",
                                "[{\"subtitle\":\"3단계 클레임 워크플로우\", \"content\":\"1단계: 인입 클레임 등록 및 현물 증빙 사진(최대 5장) 첨부 -> 2단계: 제조 공장과의 긴밀한 협업을 통한 불량 원인 분석 -> 3단계: 향후 재발 방지를 위한 구체적 시정 조치 방안을 보고서 형태로 영속 저장합니다.\"}]");
                insertOrUpdateGuide("claimDashboard", "📊 클레임 통계 및 재발 방지 지표",
                                "[{\"subtitle\":\"클레임 트렌드 및 유통 불량율\", \"content\":\"내용물 오염, 펌프 불량, 용기 깨짐 등 유형별 인입 추이와 월별 불량 추이를 시각화하여 재발율을 통계적으로 관리합니다.\"}]");

                // 8. 제조사 전용 메뉴
                insertOrUpdateGuide("manufacturerGuide", "📖 제조사 담당자 전용 업무 설명서",
                                "[{\"subtitle\":\"생산감리 사진 실시간 제출 필수\", \"content\":\"제조 공장 담당자는 신제품 생산 가동 즉시, 생산감리 화면에서 공정별 현장 증빙 사진(원료 칭량, 제조 가마, 최종 완제품 등)을 시스템에 직접 촬영/업로드하여 본사의 검토 승인을 득해야 합니다.\"}, {\"subtitle\":\"수입 검사 시험성적서(COA) 첨부 필수\", \"content\":\"원부자재 및 벌크 입고 예정 건에 대해서, 공장 검사실에서 발행된 자체 시험성적서(COA) 원본 PDF 파일을 제품 입고 전에 QMS 시스템에 반드시 등록해야 본사 창고로 정상 입고 입고 처리가 허용됩니다.\"}, {\"subtitle\":\"품질 불량 클레임 피드백 의무\", \"content\":\"본사로부터 품질 불량에 따른 클레임 대응 통보를 수신하면, 24시간 이내에 본 시스템의 클레임 상세 페이지 내에서 공장 측 1차 원인 규명서 및 시정 조치 답변안을 성실히 작성하여 전송할 의무가 있습니다.\"}]");

                // 9. 표준 업무 매뉴얼 및 규제 표준 가이드 (DEC-03, DEC-10)
                insertOrUpdateGuide("medicalDevices", "🩺 의료기기 품목 마스터 및 UDI 관리 가이드",
                                "[{\"subtitle\":\"의료기기 품목 분류 및 등급 체계\", \"content\":\"의료기기법 및 ISO 13485에 따라 1등급(신고), 2등급(인증), 3~4등급(허가)으로 구분 관리하며, 품목허가번호와 사용목적/적응증을 체계적으로 등록합니다.\"}, {\"subtitle\":\"고유기기식별코드(UDI) 및 멸균/SW 관리\", \"content\":\"기기식별자(UDI-DI)와 생산식별자(UDI-PI: LOT/유효기한/일련번호) 체계를 준수하고, 멸균 방식 및 SaMD/SiMD 소프트웨어 버전을 추적 관리합니다.\"}]");
                insertOrUpdateGuide("sopManual", "📖 표준 품질경영 매뉴얼 (SOP) 가이드",
                                "[{\"subtitle\":\"ISO 13485 & ISO 22716 표준 업무 절차서 통합\", \"content\":\"화장품 우수제조기준(ISO 22716)과 의료기기 품질경영시스템(ISO 13485)에 따른 표준 운영 절차서(SOP) 전문을 분야별로 열람하고 최신 개정 이력을 확인합니다.\"}, {\"subtitle\":\"부서별 업무 지침 및 양식 연계\", \"content\":\"품질보증, 생산관리, 시험검사, 변경관리, 부적합 및 시정조치(CAPA)에 대한 표준 지침을 전자화하여 즉시 검색하고 실무에 적용할 수 있습니다.\"}]");
                insertOrUpdateGuide("regulatoryGuide", "⚖️ 규제 표준 및 인허가 가이드",
                                "[{\"subtitle\":\"국내외 규제 요건 비교 및 해설\", \"content\":\"대한민국 식약처(MFDS), 미국 FDA, 유럽 MDR 등 글로벌 주요 규제 기관의 인허가 및 사후관리 요건을 상세히 안내합니다.\"}, {\"subtitle\":\"품질책임자 및 관리자 법정 의무\", \"content\":\"화장품 책임판매관리자 및 의료기기 품질책임자의 법정 직무 범위와 안전관리 조치 의무사항을 일목요연하게 제공합니다.\"}]");
                insertOrUpdateGuide("controlledDocuments", "📂 통제문서 및 개정관리(DMS) 가이드",
                                "[{\"subtitle\":\"통제문서 라이프사이클 및 개정 추적성\", \"content\":\"ISO 13485 §4.2.4 및 ISO 22716 §17에 부합하도록 초안(DRAFT) 작성부터 검토, 결재 승인, 배포(EFFECTIVE), 구버전 개정대체(SUPERSEDED), 폐기(OBSOLETE)까지 전 수명주기를 완벽히 추적합니다.\"}, {\"subtitle\":\"문서화 계층 체계 및 표준 서식\", \"content\":\"Level 1(품질매뉴얼), Level 2(SOP/DHF/DMR), Level 3(작업지침서/VR), Level 4(양식/서식/대외규격) 4단계 문서 체계로 품질 문서를 분류하고 변경 사유와 이력을 체계적으로 관리합니다.\"}]");
                insertOrUpdateGuide("riskManagement", "⚠️ ISO 14971 의료기기 위험관리 가이드",
                                "[{\"subtitle\":\"위해요인 3계층 모델 (Hazard-Hazardous Situation-Harm)\", \"content\":\"ISO 14971:2019 규정에 따라 잠재적 위해요인(근원)을 식별하고, 인체나 환경이 위해요인에 노출되는 위해상황 및 최종 초래되는 신체적 상해/피해(Harm)를 3계층 구조로 체계적 분석합니다.\"}, {\"subtitle\":\"위험 통제 조치의 우선순위 (Risk Control Priority)\", \"content\":\"1순위: 설계에 의한 본질적 안전(Inherent Safety) -> 2순위: 기기 자체 또는 제조공정의 보호 수단(Protective Measures) -> 3순위: 안전을 위한 정보제공(Information for Safety/라벨·매뉴얼) 순으로 통제 조치를 강구합니다.\"}, {\"subtitle\":\"잔여위험 평가 및 종합 수용성 판정\", \"content\":\"통제 조치 적용 후 잔여 심각도와 발생확률을 재평가하여 5x5 위험 매트릭스상 모든 잔여위험이 수용 가능한 영역(ACCEPTABLE/ALARP)으로 저감되었는지 입증하고, 필요 시 이익-위험 분석(Benefit-Risk Analysis)을 수행합니다.\"}]");
        }

        private void insertOrUpdateGuide(String key, String title, String sectionsJson) {
                Integer count = jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM system_page_guides WHERE page_key = ?",
                                Integer.class, key);
                if (count == null || count == 0) {
                        jdbcTemplate.update(
                                        "INSERT INTO system_page_guides (page_key, title, sections_json, created_at) VALUES (?, ?, ?, CURRENT_TIMESTAMP)",
                                        key, title, sectionsJson);
                } else {
                        // 이미 존재하는 경우, sections_json에 "title"이 포함되어 있거나 새로운 시드 내용으로 덮어쓸 필요가 있는 경우
                        String currentSections = jdbcTemplate.queryForObject(
                                        "SELECT sections_json FROM system_page_guides WHERE page_key = ?",
                                        String.class, key);

                        // 기존 데이터의 "title" 키가 포함된 구형 구조를 마이그레이션하거나 새로운 시드로 덮어씀 (자세한 콘텐츠 배포 보장)
                        if (currentSections == null || currentSections.contains("\"title\"")) {
                                jdbcTemplate.update(
                                                "UPDATE system_page_guides SET sections_json = ?, title = ?, updated_at = CURRENT_TIMESTAMP, updated_by = 'system' WHERE page_key = ?",
                                                sectionsJson, title, key);
                        }
                }
        }

        // Removed updateOrInsertGuide

        private void repairProductTableSchema() {
                log.info(">>>> [SYSTEM INIT] Aligning 'products' table schema...");
                String[] columns = {
                                "version BIGINT DEFAULT 0",
                                "ingredients TEXT",
                                "is_parent BOOLEAN DEFAULT FALSE",
                                "is_master BOOLEAN DEFAULT FALSE",
                                "is_planning_set BOOLEAN DEFAULT FALSE",
                                "opened_shelf_life_months INTEGER",
                                "capacity_fl_oz DOUBLE PRECISION",
                                "weight_oz DOUBLE PRECISION",
                                "status VARCHAR(255) DEFAULT '\uAC00\uC548'", // 가안
                                "dimensions_status VARCHAR(255) DEFAULT '\uAC00\uC548'", // 가안
                                "photo_audit_disclosed BOOLEAN DEFAULT FALSE"
                };
                for (String col : columns) {
                        String name = col.split(" ")[0];
                        try {
                                jdbcTemplate.execute("ALTER TABLE products ADD COLUMN IF NOT EXISTS " + col);
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not add column '{}' to products: {}", name,
                                                e.getMessage());
                        }
                }
        }

        private void repairDocumentRequirementsSchema() {
                try {
                        jdbcTemplate
                                        .execute("ALTER TABLE document_requirements ADD COLUMN IF NOT EXISTS security_token VARCHAR(255)");
                        jdbcTemplate
                                        .execute("ALTER TABLE document_requirements ADD COLUMN IF NOT EXISTS token_expires_at TIMESTAMP");
                        jdbcTemplate.execute(
                                        "ALTER TABLE document_requirements ADD COLUMN IF NOT EXISTS last_uploaded_by VARCHAR(255)");
                        jdbcTemplate
                                        .execute("ALTER TABLE document_requirements ADD COLUMN IF NOT EXISTS last_uploaded_at TIMESTAMP");
                        log.info(">>>> [SYSTEM INIT] 'document_requirements' schema alignment check completed.");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] 'document_requirements' schema check warning: {}", e.getMessage());
                }
        }

        private void repairChannelNoteTablesSchema() {
                try {
                        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS channel_note_categories (" +
                                        "id BIGSERIAL PRIMARY KEY, " +
                                        "category_key VARCHAR(100) NOT NULL UNIQUE, " +
                                        "category_label VARCHAR(150) NOT NULL, " +
                                        "display_order INT NOT NULL, " +
                                        "is_active BOOLEAN NOT NULL DEFAULT TRUE, " +
                                        "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, " +
                                        "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
                        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS channel_special_notes (" +
                                        "id BIGSERIAL PRIMARY KEY, " +
                                        "channel_id BIGINT NOT NULL, " +
                                        "category_id BIGINT NOT NULL, " +
                                        "note_content TEXT, " +
                                        "file_url VARCHAR(500), " +
                                        "file_type VARCHAR(50), " +
                                        "expiry_option VARCHAR(100), " +
                                        "custom_expiry_format VARCHAR(200), " +
                                        "updated_by VARCHAR(255), " +
                                        "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
                        log.info(">>>> [SYSTEM INIT] 'channel_note_categories' & 'channel_special_notes' schema check completed.");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] 'channel_note_tables' schema check warning: {}", e.getMessage());
                }
        }

        private void repairPackagingSpecTableSchema() {
                log.info(">>>> [SYSTEM INIT] Aligning 'packaging_specifications' table schema...");
                String[] columns = {
                                "container_marking_display VARCHAR(255)",
                                "container_marking_location VARCHAR(255)",
                                "container_marking_text TEXT",
                                "container_marking_lot_format VARCHAR(255)",
                                "container_marking_expiry_format VARCHAR(255)",
                                "unit_box_marking_display VARCHAR(255)",
                                "unit_box_marking_location VARCHAR(255)",
                                "unit_box_marking_text TEXT",
                                "unit_box_marking_lot_format VARCHAR(255)",
                                "unit_box_marking_expiry_format VARCHAR(255)",
                                "inbox_packaging_type VARCHAR(255)",
                                "inbox_tape_method VARCHAR(255)",
                                "outbox_total_qty INTEGER",
                                "outbox_inbox_qty INTEGER",
                                "outbox_channel_sticker_standard VARCHAR(255)",
                                "outbox_cushioning_standard VARCHAR(255)",
                                "pop_required_standard VARCHAR(255)",
                                "pallet_spec VARCHAR(255)",
                                "pallet_total_product_qty INTEGER",
                                "apply_shipping_label BOOLEAN DEFAULT TRUE",
                                "pallet_wrapped_layout_image VARCHAR(500)",
                                "pallet_wrapped_view_config TEXT"
                };
                for (String col : columns) {
                        String name = col.split(" ")[0];
                        try {
                                jdbcTemplate.execute(
                                                "ALTER TABLE packaging_specifications ADD COLUMN IF NOT EXISTS " + col);
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not add column '{}' to packaging_specifications: {}",
                                                name,
                                                e.getMessage());
                        }
                }
                try {
                        jdbcTemplate.execute(
                                        "UPDATE packaging_specifications SET container_marking_text = REPLACE(REPLACE(container_marking_text, 'LOT 20260801', 'LOT(제조번호)'), 'EXP 20290731', 'EXP YYYYMMDD 까지') WHERE container_marking_text LIKE '%20260801%' OR container_marking_text LIKE '%20290731%'");
                        jdbcTemplate.execute(
                                        "UPDATE packaging_specifications SET unit_box_marking_text = REPLACE(REPLACE(unit_box_marking_text, 'LOT 20260801', 'LOT(제조번호)'), 'EXP 20290731', 'EXP YYYYMMDD 까지') WHERE unit_box_marking_text LIKE '%20260801%' OR unit_box_marking_text LIKE '%20290731%'");
                        jdbcTemplate.execute(
                                        "UPDATE packaging_specifications SET container_marking_text = REPLACE(REPLACE(container_marking_text, 'LOT [생산배치번호]', 'LOT(제조번호)'), '[생산배치번호]', 'LOT(제조번호)') WHERE container_marking_text LIKE '%생산배치번호%'");
                        jdbcTemplate.execute(
                                        "UPDATE packaging_specifications SET unit_box_marking_text = REPLACE(REPLACE(unit_box_marking_text, 'LOT [생산배치번호]', 'LOT(제조번호)'), '[생산배치번호]', 'LOT(제조번호)') WHERE unit_box_marking_text LIKE '%생산배치번호%'");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] Legacy date cleanup warning: {}", e.getMessage());
                }
        }

        private void repairUserTableSchema() {
                log.info(">>>> [SYSTEM INIT] Aligning 'users' table schema...");
                String[] columns = {
                                "name VARCHAR(255)",
                                "company_name VARCHAR(255)",
                                "department VARCHAR(255)",
                                "failed_attempts INTEGER DEFAULT 0",
                                "locked BOOLEAN DEFAULT FALSE",
                                "password_reset_required BOOLEAN DEFAULT FALSE",
                                "last_login TIMESTAMP"
                };
                for (String col : columns) {
                        String name = col.split(" ")[0];
                        try {
                                jdbcTemplate.execute("ALTER TABLE users ADD COLUMN IF NOT EXISTS " + col);
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not add column '{}' to users: {}", name,
                                                e.getMessage());
                        }
                }
        }

        private void repairRolesTableSchema() {
                log.info(">>>> [SYSTEM INIT] Aligning 'roles' table schema...");
                String[] columns = {
                                "allowed_menus TEXT",
                                "allowed_permissions TEXT",
                                "dashboard_layout_id BIGINT"
                };
                for (String col : columns) {
                        String name = col.split(" ")[0];
                        try {
                                jdbcTemplate.execute("ALTER TABLE roles ADD COLUMN IF NOT EXISTS " + col);
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not add column '{}' to roles: {}", name,
                                                e.getMessage());
                        }
                }
        }

        private void repairOtherTablesSchema() {
                log.info(">>>> [SYSTEM INIT] Aligning other tables (Soft Delete & Guides)...");

                // claims 테이블에 낙관적 락을 위한 version 컬럼 보정
                try {
                        jdbcTemplate.execute("ALTER TABLE claims ADD COLUMN IF NOT EXISTS version BIGINT DEFAULT 0");
                        jdbcTemplate.update("UPDATE claims SET version = 0 WHERE version IS NULL");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] Could not add version column to claims: {}", e.getMessage());
                }

                // 1. 공통 소프트 델리트 컬럼 추가 (is_deleted, deleted_at)
                String[] softDeleteTables = {
                                "products", "wms_inbound", "claims", "production_audit",
                                "manufacturer_audits", "audit_templates", "audit_template_items"
                };

                for (String table : softDeleteTables) {
                        try {
                                jdbcTemplate
                                                .execute("ALTER TABLE " + table
                                                                + " ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN DEFAULT FALSE");
                                jdbcTemplate.execute("ALTER TABLE " + table
                                                + " ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMP");
                                // 기존 데이터 중 NULL인 경우 FALSE로 보정 (SQLRestriction 필터링 누락 방지)
                                jdbcTemplate.update(
                                                "UPDATE " + table + " SET is_deleted = FALSE WHERE is_deleted IS NULL");

                                // [추가] active/is_active 컬럼 보정 (조회 누락 방지)
                                try {
                                        jdbcTemplate
                                                        .execute("ALTER TABLE " + table
                                                                        + " ADD COLUMN IF NOT EXISTS active BOOLEAN DEFAULT TRUE");
                                } catch (Exception e) {
                                }
                                try {
                                        jdbcTemplate.execute(
                                                        "ALTER TABLE " + table
                                                                        + " ADD COLUMN IF NOT EXISTS is_active BOOLEAN DEFAULT TRUE");
                                } catch (Exception e) {
                                }

                                jdbcTemplate.update("UPDATE " + table + " SET active = TRUE WHERE active IS NULL");
                                jdbcTemplate.update(
                                                "UPDATE " + table + " SET is_active = TRUE WHERE is_active IS NULL");
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not repair soft delete/active for table '{}': {}",
                                                table,
                                                e.getMessage());
                        }
                }

                // 2. system_page_guides 및 brands 컬럼 추가
                try {
                        jdbcTemplate.execute(
                                        "ALTER TABLE brands ADD COLUMN IF NOT EXISTS type VARCHAR(100) DEFAULT '기타'");
                        jdbcTemplate.execute("ALTER TABLE system_page_guides ADD COLUMN IF NOT EXISTS content TEXT");
                        jdbcTemplate.execute(
                                        "ALTER TABLE system_page_guides ADD COLUMN IF NOT EXISTS updated_by VARCHAR(255)");
                        jdbcTemplate.execute(
                                        "ALTER TABLE system_page_guides ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] Could not repair system_page_guides or brands table: {}",
                                        e.getMessage());
                }

                // 3. 전체공지 일련번호 시퀀스 보정
                try {
                        jdbcTemplate.execute(
                                        "CREATE SEQUENCE IF NOT EXISTS announcement_number_seq START WITH 1 INCREMENT BY 1");
                        log.info(">>>> [SYSTEM INIT] announcement_number_seq sequence verified/created.");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] Could not create announcement_number_seq sequence: {}",
                                        e.getMessage());
                }

                // 4. 통합 알림 일련번호 시퀀스 보정
                try {
                        jdbcTemplate.execute(
                                        "CREATE SEQUENCE IF NOT EXISTS notification_number_seq START WITH 1 INCREMENT BY 1");
                        log.info(">>>> [SYSTEM INIT] notification_number_seq sequence verified/created.");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] Could not create notification_number_seq sequence: {}",
                                        e.getMessage());
                }

                // 5. 클레임 일련번호 시퀀스 보정
                try {
                        jdbcTemplate.execute(
                                        "CREATE SEQUENCE IF NOT EXISTS claim_number_seq START WITH 1 INCREMENT BY 1");
                        log.info(">>>> [SYSTEM INIT] claim_number_seq sequence verified/created.");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] Could not create claim_number_seq sequence: {}", e.getMessage());
                }

                // 6. stored_files 대용량 파일 데이터 (BLOB/BYTEA) 크기 보정 (H2 기본 255바이트 초과 방지)
                try {
                        jdbcTemplate.execute("ALTER TABLE stored_files ALTER COLUMN file_data SET DATA TYPE BLOB");
                        log.info(">>>> [SYSTEM INIT] stored_files.file_data column type enlarged to BLOB.");
                } catch (Exception e) {
                        try {
                                jdbcTemplate.execute("ALTER TABLE stored_files ALTER COLUMN file_data TYPE BYTEA");
                        } catch (Exception ignored) {
                        }
                }
        }

        private void performDataAudit() {
                try {
                        Long users = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Long.class);
                        Long roles = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM roles", Long.class);
                        Long products = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM products", Long.class);
                        Long layouts = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM dashboard_layouts",
                                        Long.class);
                        Long packagingSpecs = jdbcTemplate.queryForObject(
                                        "SELECT COUNT(*) FROM packaging_specifications",
                                        Long.class);

                        log.info(">>>> [SYSTEM AUDIT] users: {}, roles: {}, products: {}, layouts: {}, packagingSpecs: {}",
                                        users,
                                        roles, products,
                                        layouts, packagingSpecs);
                        if (packagingSpecs > 0) {
                                java.util.List<java.util.Map<String, Object>> latestSpecs = jdbcTemplate.queryForList(
                                                "SELECT ps.id, p.item_code, p.product_name, ps.version, ps.last_modified_by FROM packaging_specifications ps JOIN products p ON ps.product_id = p.id ORDER BY ps.last_modified_at DESC LIMIT 5");
                                log.info(">>>> [SYSTEM AUDIT] Latest packaging specifications: {}", latestSpecs);
                        }
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM AUDIT] Failed to perform count audit: {}", e.getMessage());
                }
        }

        public void repairAllSequences() {
                log.info(">>>> [SYSTEM INIT] Repairing AUTO_INCREMENT sequences after potential bulk inserts...");
                boolean isPostgres = env.getProperty("spring.datasource.url", "").contains("postgresql");

                try {
                        if (isPostgres) {
                                java.util.List<String> tables = jdbcTemplate.queryForList(
                                                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE'",
                                                String.class);
                                for (String table : tables) {
                                        try {
                                                Integer count = jdbcTemplate.queryForObject(
                                                                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = 'public' AND table_name = ? AND column_name = 'id'",
                                                                Integer.class, table);
                                                if (count != null && count > 0) {
                                                        jdbcTemplate.execute("SELECT setval(pg_get_serial_sequence('"
                                                                        + table
                                                                        + "', 'id'), COALESCE((SELECT MAX(id) FROM "
                                                                        + table + "), 0) + 1, false)");
                                                }
                                        } catch (Exception e) {
                                                log.debug("Could not repair postgres sequence for table {}: {}", table,
                                                                e.getMessage());
                                        }
                                }
                                log.info(">>>> [SYSTEM INIT] Handled POSTGRESQL sequence repairs for {} tables.",
                                                tables.size());
                        } else {
                                java.util.List<String> tables = jdbcTemplate.queryForList(
                                                "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_TYPE = 'BASE TABLE'",
                                                String.class);
                                for (String table : tables) {
                                        try {
                                                Integer count = jdbcTemplate.queryForObject(
                                                                "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = ? AND COLUMN_NAME = 'ID'",
                                                                Integer.class, table);
                                                if (count != null && count > 0) {
                                                        jdbcTemplate.execute("ALTER TABLE " + table
                                                                        + " ALTER COLUMN ID RESTART WITH (SELECT COALESCE(MAX(ID), 0) + 1 FROM "
                                                                        + table
                                                                        + ")");
                                                }
                                        } catch (Exception e) {
                                                log.debug("Could not repair h2 sequence for table {}: {}", table,
                                                                e.getMessage());
                                        }
                                }
                                log.info(">>>> [SYSTEM INIT] Handled H2 sequence repairs for {} tables.",
                                                tables.size());
                        }
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] Failed to repair sequences: {}", e.getMessage());
                }
        }

        private void repairRegulatoryIngredientsTableSchema() {
                log.info(">>>> [SYSTEM INIT] Aligning 'regulatory_ingredients' unique constraints...");
                String[] dropStatements = {
                                // PostgreSQL default constraint
                                "ALTER TABLE regulatory_ingredients DROP CONSTRAINT IF EXISTS regulatory_ingredients_inci_name_key",
                                // Hibernate auto-generated constraints
                                "ALTER TABLE regulatory_ingredients DROP CONSTRAINT IF EXISTS uk_380bierkp83sbnh6w1e3j74nt",
                                "ALTER TABLE regulatory_ingredients DROP CONSTRAINT IF EXISTS uk380bierkp83sbnh6w1e3j74nt",
                                "ALTER TABLE regulatory_ingredients DROP CONSTRAINT IF EXISTS \"UK_380BIERKP83SBNH6W1E3J74NT\"",
                                // Drop indexes
                                "DROP INDEX IF EXISTS uk_380bierkp83sbnh6w1e3j74nt",
                                "DROP INDEX IF EXISTS uk380bierkp83sbnh6w1e3j74nt",
                                "DROP INDEX IF EXISTS \"UK_380BIERKP83SBNH6W1E3J74NT\"",
                                "DROP INDEX IF EXISTS \"UK_380BIERKP83SBNH6W1E3J74NT_INDEX_C\""
                };
                for (String sql : dropStatements) {
                        try {
                                jdbcTemplate.execute(sql);
                        } catch (Exception e) {
                                log.debug(">>>> [SYSTEM INIT] Dropping unique constraint/index skipped: {} ({})", sql,
                                                e.getMessage());
                        }
                }
        }

        private void seedDummyProducts() {
                log.info(">>>> [SYSTEM INIT] Seeding Dummy Products for testing...");
                try {
                        Integer brandCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM brands", Integer.class);
                        if (brandCount == null || brandCount == 0) {
                                jdbcTemplate.update("INSERT INTO brands (name) VALUES (?)", "더파운더즈");
                        }

                        // [보조] manufacturers 테이블에 "한국콜마"가 없으면 먼저 인서트
                        Integer kolmarMfrExists = jdbcTemplate
                                        .queryForObject("SELECT COUNT(*) FROM manufacturers WHERE name = '한국콜마'",
                                                        Integer.class);
                        if (kolmarMfrExists == null || kolmarMfrExists == 0) {
                                jdbcTemplate.update(
                                                "INSERT INTO manufacturers (identification_code, manufacturer_code, name, category, contact_person, phone_number, email, active) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                                                "M001", "M001", "한국콜마", "화장품", "김콜마", "010-9999-8888",
                                                "kolmar@example.com", true);
                                log.info(">>>> [SYSTEM INIT] Seeded '한국콜마' manufacturer early for products.");
                        }
                        Long mfrId = jdbcTemplate.queryForObject(
                                        "SELECT id FROM manufacturers WHERE name = '한국콜마' LIMIT 1",
                                        Long.class);

                        Integer productCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM products",
                                        Integer.class);
                        if (productCount == null || productCount == 0) {
                                Long brandId = jdbcTemplate.queryForObject("SELECT id FROM brands LIMIT 1", Long.class);

                                jdbcTemplate.update(
                                                "INSERT INTO products (item_code, product_name, english_product_name, brand_id, manufacturer_id, capacity, weight, status, active, is_deleted, created_at, updated_at, is_master, is_parent, is_planning_set, photo_audit_disclosed, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?, ?, ?, ?, 0)",
                                                "PRD-2026-001", "모이스처 수분 크림 50ml", "Moisture Cream 50ml", brandId,
                                                mfrId, "50ml", "100g", "양산",
                                                true, false, false, false, false, false);

                                jdbcTemplate.update(
                                                "INSERT INTO products (item_code, product_name, english_product_name, brand_id, manufacturer_id, capacity, weight, status, active, is_deleted, created_at, updated_at, is_master, is_parent, is_planning_set, photo_audit_disclosed, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?, ?, ?, ?, 0)",
                                                "PRD-2026-002", "안티에이징 세럼 30ml", "Anti-aging Serum 30ml", brandId,
                                                mfrId, "30ml", "80g", "가안",
                                                true, false, false, false, false, false);
                        }

                        // [보정] PARENT-001 부모 품목이 존재하지 않으면 추가 인서트
                        Integer parentExists = jdbcTemplate
                                        .queryForObject("SELECT COUNT(*) FROM products WHERE item_code = 'PARENT-001'",
                                                        Integer.class);
                        if (parentExists == null || parentExists == 0) {
                                Long brandId = jdbcTemplate.queryForObject("SELECT id FROM brands LIMIT 1", Long.class);
                                jdbcTemplate.update(
                                                "INSERT INTO products (item_code, product_name, english_product_name, brand_id, manufacturer_id, capacity, weight, status, active, is_deleted, created_at, updated_at, is_master, is_parent, is_planning_set, photo_audit_disclosed, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, ?, ?, ?, ?, 0)",
                                                "PARENT-001", "기준 마스터 본품", "Master Parent Product", brandId, mfrId,
                                                "100ml", "150g", "양산", true,
                                                false, true, true, false, false);
                                log.info(">>>> [SYSTEM INIT] Seeded 'PARENT-001' parent product.");
                        }

                        // [마스터 시딩] PARENT-001 품목 데이터 및 포장사양서를 비어있는 필드 없이 완벽한 표준 마스터 데이터로 채움
                        try {
                                jdbcTemplate.update(
                                                "UPDATE products SET " +
                                                                "product_name = '[기준 마스터] 프리미엄 센텔라 수분 크림', " +
                                                                "english_product_name = 'Premium Centella Moisture Cream', "
                                                                +
                                                                "capacity = '100ml', capacity_fl_oz = 3.38, weight = '120g', weight_oz = 4.23, "
                                                                +
                                                                "width = 48.0, length = 48.0, height = 140.0, width_inch = 1.89, length_inch = 1.89, height_inch = 5.51, "
                                                                +
                                                                "material_body = 'PET-G', material_cap = 'PP 원터치', material_outer_box = '종이(FSC 350g/m²)', "
                                                                +
                                                                "material_label = 'PP 유포지', material_sealing = '알루미늄 씰', material_remarks = '친환경 FSC 인증 지류 및 단일재질 적용', "
                                                                +
                                                                "manufacturer_container = '연우', manufacturer_outer_box = '태양당인쇄', "
                                                                +
                                                                "shelf_life_months = 36, opened_shelf_life_months = 12, "
                                                                +
                                                                "product_barcode = '8809123456789', inbox_barcode = '18809123456783', outbox_barcode = '18809123456786', "
                                                                +
                                                                "recycle_grade = '우수', recycle_eval_no = '2026-RE-101', recycle_material = 'PET-G/PP', "
                                                                +
                                                                "has_inbox = true, inbox_quantity = 10, inbox_width = 200, inbox_length = 300, inbox_height = 120, inbox_weight = 1.5, "
                                                                +
                                                                "outbox_quantity = 40, outbox_width = 420, outbox_length = 320, outbox_height = 260, outbox_weight = 6.8, "
                                                                +
                                                                "pallet_quantity = 1200, pallet_width = 1100, pallet_length = 1100, pallet_height = 1200 "
                                                                +
                                                                "WHERE item_code = 'PARENT-001'");

                                Long parentProdId = jdbcTemplate
                                                .queryForObject("SELECT id FROM products WHERE item_code = 'PARENT-001' LIMIT 1",
                                                                Long.class);
                                if (parentProdId != null) {
                                        Integer specCount = jdbcTemplate.queryForObject(
                                                        "SELECT COUNT(*) FROM packaging_specifications WHERE product_id = ?",
                                                        Integer.class,
                                                        parentProdId);
                                        if (specCount == null || specCount == 0) {
                                                jdbcTemplate.update(
                                                                "INSERT INTO packaging_specifications (" +
                                                                                "product_id, barcode, lab_number, planner_name, designer_name, qc_name, management_type, barcode_manager, "
                                                                                +
                                                                                "marking_method, marking_standard, container_marking_display, container_marking_location, container_marking_text, container_marking_expiry_format, "
                                                                                +
                                                                                "unit_box_marking_display, unit_box_marking_location, unit_box_marking_text, unit_box_marking_expiry_format, "
                                                                                +
                                                                                "inbox_use_yn, inbox_packaging_type, inbox_tape_method, inbox_qty, inbox_size, inbox_tape_banding, inbox_interlayer_sheet, inbox_material, "
                                                                                +
                                                                                "outbox_type, outbox_qty, outbox_size, outbox_tape_banding, outbox_interlayer_sheet, outbox_material, "
                                                                                +
                                                                                "outbox_channel_sticker_standard, outbox_cushioning_standard, pop_required_standard, outbox_remarks, "
                                                                                +
                                                                                "pallet_type_str, pallet_spec, pallet_height_limit, one_pallet_height, one_pallet_weight, pallet_precautions, remarks, "
                                                                                +
                                                                                "is_deleted, created_at, last_modified_at, version) "
                                                                                +
                                                                                "VALUES (?, '8809123456789', 'LAB-2026-001', '김개발', '이디자인', '박품질', '러닝', '최바코드', "
                                                                                +
                                                                                "'인쇄', '표준 2줄 착인', '인쇄', '용기 하단 2줄 착인', 'LOT(제조번호)\nEXP YYYYMMDD 까지', 'YYYYMMDD', "
                                                                                +
                                                                                "'인쇄', '단상자 하단 2줄 착인', 'LOT(제조번호)\nEXP YYYYMMDD 까지', 'YYYYMMDD', "
                                                                                +
                                                                                "'O', 'A형 박스', '일자 테이핑(H)', 10, '200x300x120', 'N', 'N', 'SK.S.S.K.K', "
                                                                                +
                                                                                "'A형 박스', 40, '420x320x260', 'N', 'N', 'KLB.S.S.K.K', "
                                                                                +
                                                                                "'채널 전용 스티커 부착 필수', '박스 상단 빈공간 비닐 에어캡 완충재 투입', 'POP 부착/동봉 필수', '상습 찌그러짐 주의', "
                                                                                +
                                                                                "'AJU 11형 플라스틱', '1100x1100x150', '1200', 1200.0, 272.0, '패드 및 각대 부착 필수 / 랩핑 4회 밀봉', '기준 마스터 표준 사양서', "
                                                                                +
                                                                                "false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                                                                parentProdId);
                                                log.info(">>>> [SYSTEM INIT] Created complete master packaging specification for PARENT-001.");
                                        } else {
                                                jdbcTemplate.update(
                                                                "UPDATE packaging_specifications SET " +
                                                                                "barcode = '8809123456789', lab_number = 'LAB-2026-001', planner_name = '김개발', designer_name = '이디자인', qc_name = '박품질', barcode_manager = '최바코드', "
                                                                                +
                                                                                "container_marking_display = '인쇄', container_marking_location = '용기 하단 2줄 착인', container_marking_text = 'LOT(제조번호)\nEXP YYYYMMDD 까지', container_marking_expiry_format = 'YYYYMMDD', "
                                                                                +
                                                                                "unit_box_marking_display = '인쇄', unit_box_marking_location = '단상자 하단 2줄 착인', unit_box_marking_text = 'LOT(제조번호)\nEXP YYYYMMDD 까지', unit_box_marking_expiry_format = 'YYYYMMDD', "
                                                                                +
                                                                                "inbox_use_yn = 'O', inbox_packaging_type = 'A형 박스', inbox_tape_method = '일자 테이핑(H)', inbox_qty = 10, inbox_size = '200x300x120', inbox_material = 'SK.S.S.K.K', "
                                                                                +
                                                                                "outbox_type = 'A형 박스', outbox_qty = 40, outbox_size = '420x320x260', outbox_material = 'KLB.S.S.K.K', "
                                                                                +
                                                                                "outbox_channel_sticker_standard = '채널 전용 스티커 부착 필수', outbox_cushioning_standard = '박스 상단 빈공간 비닐 에어캡 완충재 투입', pop_required_standard = 'POP 부착/동봉 필수', "
                                                                                +
                                                                                "pallet_type_str = 'AJU 11형 플라스틱', pallet_spec = '1100x1100x150', pallet_height_limit = '1200', one_pallet_height = 1200.0, one_pallet_weight = 272.0, "
                                                                                +
                                                                                "pallet_precautions = '패드 및 각대 부착 필수 / 랩핑 4회 밀봉', remarks = '기준 마스터 표준 사양서' "
                                                                                +
                                                                                "WHERE product_id = ?",
                                                                parentProdId);
                                                log.info(
                                                                ">>>> [SYSTEM INIT] Updated packaging specification of PARENT-001 with full master data.");
                                        }
                                }
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not update full master data for PARENT-001: {}",
                                                e.getMessage());
                        }

                        // [보정] 기존에 오등록된 PRD-2026-001, PRD-2026-002, PARENT-001 품목의 제조사를 한국콜마로 강제 업데이트
                        try {
                                int updatedDummyProducts = jdbcTemplate.update(
                                                "UPDATE products SET manufacturer_id = ? WHERE item_code IN ('PRD-2026-001', 'PRD-2026-002', 'PARENT-001')",
                                                mfrId);
                                log.info(">>>> [SYSTEM INIT] Repaired manufacturer for dummy products to '한국콜마'. count: {}",
                                                updatedDummyProducts);
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not repair dummy products manufacturer: {}",
                                                e.getMessage());
                        }

                        // [보정] KOLMAR- 로 시작하는 제품들의 제조사 정보를 한국콜마로 자동 보정
                        try {
                                int updatedMfrId = jdbcTemplate.update(
                                                "UPDATE products SET manufacturer_id = ? WHERE item_code LIKE 'KOLMAR-%' AND manufacturer_id IS NULL",
                                                mfrId);
                                int updatedMfr = jdbcTemplate.update(
                                                "UPDATE products SET manufacturer = '한국콜마' WHERE item_code LIKE 'KOLMAR-%' AND manufacturer IS NULL");
                                int updatedDisclosed = jdbcTemplate.update(
                                                "UPDATE products SET photo_audit_disclosed = true WHERE item_code LIKE 'KOLMAR-%' AND photo_audit_disclosed IS NULL");
                                log.info(
                                                ">>>> [SYSTEM INIT] Repaired manufacturer for KOLMAR products. updatedMfrId: {}, updatedMfr: {}, updatedDisclosed: {}",
                                                updatedMfrId, updatedMfr, updatedDisclosed);
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not repair KOLMAR products manufacturer: {}",
                                                e.getMessage());
                        }

                        // [보정] products 테이블의 공란들 채우기
                        try {
                                jdbcTemplate.update(
                                                "UPDATE products SET " +
                                                                "english_product_name = COALESCE(english_product_name, 'Premium Centella Cleanser'), "
                                                                +
                                                                "has_inbox = COALESCE(has_inbox, true), " +
                                                                "opened_shelf_life_months = COALESCE(opened_shelf_life_months, 12), "
                                                                +
                                                                "shelf_life_months = COALESCE(shelf_life_months, 36), "
                                                                +
                                                                "capacity = COALESCE(capacity, '150ml'), " +
                                                                "weight = COALESCE(weight, '180g'), " +
                                                                "recycle_grade = COALESCE(recycle_grade, '우수'), " +
                                                                "recycle_eval_no = COALESCE(recycle_eval_no, '2026-RE-009'), "
                                                                +
                                                                "recycle_material = COALESCE(recycle_material, 'PP/LDPE'), "
                                                                +
                                                                "parent_item_code = CASE " +
                                                                "  WHEN item_code IN ('PARENT-001', 'KOLMAR-MASTER-001') OR is_parent = true OR is_master = true THEN NULL "
                                                                +
                                                                "  WHEN parent_item_code = item_code THEN NULL " +
                                                                "  ELSE COALESCE(parent_item_code, 'PARENT-001') " +
                                                                "END, " +
                                                                "inbox_quantity = COALESCE(inbox_quantity, 10), " +
                                                                "inbox_width = COALESCE(inbox_width, 250), " +
                                                                "inbox_length = COALESCE(inbox_length, 350), " +
                                                                "inbox_height = COALESCE(inbox_height, 150), " +
                                                                "inbox_weight = COALESCE(inbox_weight, 1.8), " +
                                                                "outbox_quantity = COALESCE(outbox_quantity, 40), " +
                                                                "outbox_width = COALESCE(outbox_width, 520), " +
                                                                "outbox_length = COALESCE(outbox_length, 370), " +
                                                                "outbox_height = COALESCE(outbox_height, 320), " +
                                                                "outbox_weight = COALESCE(outbox_weight, 8.5), " +
                                                                "pallet_quantity = COALESCE(pallet_quantity, 1200), " +
                                                                "pallet_width = COALESCE(pallet_width, 1100), " +
                                                                "pallet_length = COALESCE(pallet_length, 1100), " +
                                                                "pallet_height = COALESCE(pallet_height, 1200)");
                                jdbcTemplate.update(
                                                "UPDATE products SET parent_item_code = NULL WHERE item_code = parent_item_code OR item_code IN ('PARENT-001', 'KOLMAR-MASTER-001') OR is_parent = true OR is_master = true");
                                log.info(
                                                ">>>> [SYSTEM INIT] Repaired/Filled dummy data for empty product fields and cleaned circular parent references.");
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not fill empty product fields: {}", e.getMessage());
                        }

                        // [추가] 마스터 품목 및 채널별 품목 데이터 시딩 (제조사: 한국콜마, 세부 정보 일괄 적용)
                        try {
                                // KOLMAR-MASTER-001 마스터 품목 업데이트/보정
                                jdbcTemplate.update(
                                                "UPDATE products SET " +
                                                                "product_name = '[마스터] 한국콜마 에센스', " +
                                                                "english_product_name = '[Master] Kolmar Essence', " +
                                                                "capacity = '50ml', capacity_fl_oz = 1.69, weight = '95g', weight_oz = 3.35, "
                                                                +
                                                                "width = 38.0, length = 38.0, height = 125.0, width_inch = 1.50, length_inch = 1.50, height_inch = 4.92, "
                                                                +
                                                                "material_body = '유리(초자)', material_cap = '스포이드(PP+고무)', material_outer_box = 'CCP 종이(300g)', "
                                                                +
                                                                "material_label = '투명 PET', material_sealing = '수축필름', material_remarks = '유리 용기 완충을 위한 단상자 내벽 설계', "
                                                                +
                                                                "manufacturer_container = '삼화', manufacturer_outer_box = '두원팩', "
                                                                +
                                                                "recycle_grade = '우수', recycle_eval_no = '2026-RE-102', recycle_material = '유리/PP' "
                                                                +
                                                                "WHERE item_code = 'KOLMAR-MASTER-001'");

                                Integer kolmarMasterExists = jdbcTemplate.queryForObject(
                                                "SELECT COUNT(*) FROM products WHERE item_code = 'KOLMAR-MASTER-001'",
                                                Integer.class);
                                if (kolmarMasterExists == null || kolmarMasterExists == 0) {
                                        Long brandId = jdbcTemplate.queryForObject("SELECT id FROM brands LIMIT 1",
                                                        Long.class);
                                        mfrId = jdbcTemplate.queryForObject(
                                                        "SELECT id FROM manufacturers WHERE name = '한국콜마' LIMIT 1",
                                                        Long.class);

                                        // 1. 마스터 품목 생성 (모든 규격/물류/재활용 정보 입력)
                                        jdbcTemplate.update(
                                                        "INSERT INTO products (item_code, product_name, english_product_name, brand_id, manufacturer_id, "
                                                                        +
                                                                        "capacity, capacity_fl_oz, weight, weight_oz, width, length, height, width_inch, length_inch, height_inch, "
                                                                        +
                                                                        "material_body, material_cap, material_outer_box, material_label, material_sealing, material_remarks, manufacturer_container, manufacturer_outer_box, "
                                                                        +
                                                                        "status, active, is_deleted, created_at, updated_at, is_master, is_parent, "
                                                                        +
                                                                        "is_planning_set, photo_audit_disclosed, version, opened_shelf_life_months, shelf_life_months, "
                                                                        +
                                                                        "recycle_grade, recycle_eval_no, recycle_material, has_inbox, "
                                                                        +
                                                                        "inbox_quantity, inbox_width, inbox_length, inbox_height, inbox_weight, "
                                                                        +
                                                                        "outbox_quantity, outbox_width, outbox_length, outbox_height, outbox_weight, "
                                                                        +
                                                                        "pallet_quantity, pallet_width, pallet_length, pallet_height) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, true, true, "
                                                                        +
                                                                        "false, true, 1, 12, 36, '우수', '2026-RE-102', '유리/PP', true, "
                                                                        +
                                                                        "10, 200, 300, 120, 1.2, " +
                                                                        "40, 420, 320, 260, 5.5, " +
                                                                        "1200, 1100, 1100, 1200)",
                                                        "KOLMAR-MASTER-001", "[마스터] 한국콜마 에센스",
                                                        "[Master] Kolmar Essence", brandId, mfrId,
                                                        "50ml", 1.69, "95g", 3.35, 38.0, 38.0, 125.0, 1.50, 1.50, 4.92,
                                                        "유리(초자)", "스포이드(PP+고무)", "CCP 종이(300g)", "투명 PET", "수축필름",
                                                        "유리 용기 완충을 위한 단상자 내벽 설계", "삼화",
                                                        "두원팩",
                                                        "양산", true, false);
                                        log.info(">>>> [SYSTEM INIT] Seeded 'KOLMAR-MASTER-001' master parent product with full details.");

                                        // 2. 13개 채널별 자식 품목 생성 (부모와 동일한 규격 정보 세팅)
                                        String[][] channelsData = {
                                                        { "일반(GENERAL)", "KOLMAR-CH-GENERAL", "[일반] 한국콜마 에센스" },
                                                        { "올리브영(OY)", "KOLMAR-CH-OY", "[올리브영] 한국콜마 에센스" },
                                                        { "군마트(PX)", "KOLMAR-CH-PX", "[군마트] 한국콜마 에센스" },
                                                        { "일본/온라인(JP/ON)", "KOLMAR-CH-JP-ON", "[일본/온라인] 한국콜마 에센스" },
                                                        { "일본/오프라인(JP/OFF)", "KOLMAR-CH-JP-OFF", "[일본/오프라인] 한국콜마 에센스" },
                                                        { "일본/아마존(JP/AMZ)", "KOLMAR-CH-JP-AMZ", "[일본/아마존] 한국콜마 에센스" },
                                                        { "글로벌(GLB)", "KOLMAR-CH-GLB", "[글로벌] 한국콜마 에센스" },
                                                        { "미국/아마존(US/AMZ)", "KOLMAR-CH-US-AMZ", "[미국/아마존] 한국콜마 에센스" },
                                                        { "유럽(EU)", "KOLMAR-CH-EU", "[유럽] 한국콜마 에센스" },
                                                        { "올리브영/역직구(OY/US)", "KOLMAR-CH-OY-US", "[올리브영/역직구] 한국콜마 에센스" },
                                                        { "유럽/아마존(EU/AMZ)", "KOLMAR-CH-EU-AMZ", "[유럽/아마존] 한국콜마 에센스" },
                                                        { "미국/OTC(OTC)", "KOLMAR-CH-OTC", "[미국/OTC] 한국콜마 에센스" },
                                                        { "할랄(HALAL)", "KOLMAR-CH-HALAL", "[할랄] 한국콜마 에센스" }
                                        };

                                        for (String[] cd : channelsData) {
                                                String chanName = cd[0];
                                                String itemCode = cd[1];
                                                String prodName = cd[2];

                                                // 제품 인서트
                                                jdbcTemplate.update(
                                                                "INSERT INTO products (item_code, product_name, english_product_name, brand_id, manufacturer_id, "
                                                                                +
                                                                                "capacity, weight, status, active, is_deleted, created_at, updated_at, is_master, is_parent, "
                                                                                +
                                                                                "is_planning_set, photo_audit_disclosed, parent_item_code, version, "
                                                                                +
                                                                                "opened_shelf_life_months, shelf_life_months, recycle_grade, recycle_eval_no, recycle_material, has_inbox, "
                                                                                +
                                                                                "inbox_quantity, inbox_width, inbox_length, inbox_height, inbox_weight, "
                                                                                +
                                                                                "outbox_quantity, outbox_width, outbox_length, outbox_height, outbox_weight, "
                                                                                +
                                                                                "pallet_quantity, pallet_width, pallet_length, pallet_height) "
                                                                                +
                                                                                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, false, false, "
                                                                                +
                                                                                "false, true, 'KOLMAR-MASTER-001', 1, "
                                                                                +
                                                                                "12, 36, '우수', '2026-RE-101', 'PET-G/PP', true, "
                                                                                +
                                                                                "10, 200, 300, 120, 1.5, " +
                                                                                "40, 420, 320, 260, 6.8, " +
                                                                                "1200, 1100, 1100, 1200)",
                                                                itemCode, prodName, prodName + " (Eng)", brandId, mfrId,
                                                                "100ml", "120g", "양산", true,
                                                                false);

                                                // 신규 인서트한 제품 ID 조회
                                                Long prodId = jdbcTemplate.queryForObject(
                                                                "SELECT id FROM products WHERE item_code = ? LIMIT 1",
                                                                Long.class, itemCode);
                                                // 채널 ID 조회
                                                Long chanId = jdbcTemplate.queryForObject(
                                                                "SELECT id FROM sales_channels WHERE name = ? LIMIT 1",
                                                                Long.class, chanName);

                                                if (prodId != null && chanId != null) {
                                                        jdbcTemplate.update(
                                                                        "INSERT INTO product_sales_channels (product_id, channel_id) VALUES (?, ?)",
                                                                        prodId, chanId);
                                                }
                                        }
                                        log.info(">>>> [SYSTEM INIT] Seeded 13 channel-specific Kolmar products with full details.");
                                }
                        } catch (Exception e) {
                                log.error(">>>> [SYSTEM INIT] [ERROR] Failed to seed Kolmar test products: {}",
                                                e.getMessage(), e);
                        }

                        // Seed 3 test claims for 한국콜마 (제조사 확인 중 & 답변 완료 상태)
                        try {
                                Integer claimCount = jdbcTemplate.queryForObject(
                                                "SELECT COUNT(*) FROM claims WHERE claim_number = 'CLM-20260627-901'",
                                                Integer.class);
                                if (claimCount == null || claimCount == 0) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO claims (claim_number, receipt_date, country, item_code, product_name, lot_number, manufacturer, occurrence_qty, primary_category, claim_content, quality_status, shared_with_manufacturer, mfr_status, mfr_root_cause_analysis, mfr_preventative_action, is_critical_claim, critical_request_status, is_deleted, created_at, updated_at, version) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                                                        "CLM-20260627-901", java.time.LocalDate.now(), "한국",
                                                        "PRD-2026-001", "모이스처 수분 크림 50ml",
                                                        "LOT-202606A", "한국콜마", 100, "용기불량",
                                                        "튜브 끝단 실링 터짐 현상 발생으로 내용물 누출", "1. 클레임 접수", true,
                                                        "3. 대책수립", "포장 공정 중 실링 기계의 오작동 및 온도 관리 이탈로 인한 튜브 미세 접착 불량",
                                                        "실링기 온도 가열 센서 및 압력 감도 조절장치 업그레이드 완료. 작업 시작 전 초물 검사 관리 가이드 추가.",
                                                        true, "SUBMITTED");
                                        jdbcTemplate.update(
                                                        "INSERT INTO claims (claim_number, receipt_date, country, item_code, product_name, lot_number, manufacturer, occurrence_qty, primary_category, claim_content, quality_status, shared_with_manufacturer, mfr_status, mfr_root_cause_analysis, mfr_preventative_action, is_critical_claim, critical_request_status, is_deleted, created_at, updated_at, version) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                                                        "CLM-20260627-902", java.time.LocalDate.now(), "일본",
                                                        "PRD-2026-001", "모이스처 수분 크림 50ml",
                                                        "LOT-202606B", "한국콜마", 50, "내용물 불량", "크림 층 분리 현상 발생 및 악취 보고",
                                                        "1. 클레임 접수", true, "3. 대책수립",
                                                        "원자재 입고 검사 시 유화제의 분산도 균일성 체크 누락으로 인한 장기 보관 안정성 훼손",
                                                        "제조배치 유화 분산 공정 시간 15분 연장 및 QC 원료 성상 검사 기준표 개정 적용.", true,
                                                        "SUBMITTED");
                                        jdbcTemplate.update(
                                                        "INSERT INTO claims (claim_number, receipt_date, country, item_code, product_name, lot_number, manufacturer, occurrence_qty, primary_category, claim_content, quality_status, shared_with_manufacturer, mfr_status, mfr_root_cause_analysis, mfr_preventative_action, is_critical_claim, critical_request_status, is_deleted, created_at, updated_at, version) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                                                        "CLM-20260627-903", java.time.LocalDate.now(), "미국",
                                                        "PRD-2026-001", "모이스처 수분 크림 50ml",
                                                        "LOT-202606C", "한국콜마", 200, "포장불량",
                                                        "단상자 겉면 인쇄 번짐 및 바코드 인식 불가 오류", "1. 클레임 접수", true,
                                                        "3. 대책수립", "인쇄용 잉크 피딩 롤러의 고압 분사 노즐 이물질 흡착으로 인한 인쇄 불량 발생",
                                                        "노즐 클리닝 주기를 매 2시간으로 단축하고, 비전 카메라 불량 자동 검출 장치 감도 교정.", true,
                                                        "SUBMITTED");
                                        log.info(">>>> [SYSTEM INIT] Seeded 3 test claims for 한국콜마.");
                                }
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not seed test claims: {}", e.getMessage(), e);
                        }

                        // Seed WMS Inbounds for PRD-2026-001 (기존 입고 누락 해결)
                        try {
                                Integer inboundPrdCount = jdbcTemplate.queryForObject(
                                                "SELECT COUNT(*) FROM wms_inbound WHERE grn_number = 'GRN-20260625-001'",
                                                Integer.class);
                                if (inboundPrdCount == null || inboundPrdCount == 0) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260625-001', 'PRD-2026-001', '모이스처 수분 크림 50ml', 1000, '한국콜마', CURRENT_TIMESTAMP, 'LOT-202606A', false, CURRENT_TIMESTAMP)");
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260625-002', 'PRD-2026-001', '모이스처 수분 크림 50ml', 800, '한국콜마', CURRENT_TIMESTAMP, 'LOT-202606B', false, CURRENT_TIMESTAMP)");
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260625-003', 'PRD-2026-001', '모이스처 수분 크림 50ml', 600, '한국콜마', CURRENT_TIMESTAMP, 'LOT-202606C', false, CURRENT_TIMESTAMP)");
                                        log.info(">>>> [SYSTEM INIT] Seeded WMS inbounds for PRD-2026-001.");
                                }
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not seed WMS inbounds for PRD-2026-001: {}",
                                                e.getMessage());
                        }

                        // Seed WMS Inbounds for Kolmar products (PPM 분석 샘플 데이터)
                        try {
                                Integer inboundCount = jdbcTemplate.queryForObject(
                                                "SELECT COUNT(*) FROM wms_inbound WHERE grn_number = 'GRN-20260725-001'",
                                                Integer.class);
                                if (inboundCount == null || inboundCount == 0) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260725-001', 'KOLMAR-CH-GENERAL', '[일반] 한국콜마 에센스', 500, '한국콜마', CURRENT_TIMESTAMP, 'LOT-KOLMAR-001', false, CURRENT_TIMESTAMP)");
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260725-002', 'KOLMAR-CH-OY', '[올리브영] 한국콜마 에센스', 400, '한국콜마', CURRENT_TIMESTAMP, 'LOT-KOLMAR-001', false, CURRENT_TIMESTAMP)");
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260725-003', 'KOLMAR-CH-PX', '[군마트] 한국콜마 에센스', 300, '한국콜마', CURRENT_TIMESTAMP, 'LOT-KOLMAR-002', false, CURRENT_TIMESTAMP)");
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260725-004', 'KOLMAR-CH-JP-ON', '[일본/온라인] 한국콜마 에센스', 200, '한국콜마', CURRENT_TIMESTAMP, 'LOT-KOLMAR-002', false, CURRENT_TIMESTAMP)");
                                        // LOT-KOLMAR-003 및 다변화 추가 입고
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260725-005', 'KOLMAR-CH-GENERAL', '[일반] 한국콜마 에센스', 350, '한국콜마', CURRENT_TIMESTAMP, 'LOT-KOLMAR-003', false, CURRENT_TIMESTAMP)");
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260725-006', 'KOLMAR-CH-OY', '[올리브영] 한국콜마 에센스', 250, '한국콜마', CURRENT_TIMESTAMP, 'LOT-KOLMAR-003', false, CURRENT_TIMESTAMP)");
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260725-007', 'KOLMAR-CH-JP-ON', '[일본/온라인] 한국콜마 에센스', 150, '한국콜마', CURRENT_TIMESTAMP, 'LOT-KOLMAR-001', false, CURRENT_TIMESTAMP)");
                                        log.info(">>>> [SYSTEM INIT] Seeded 7 test WMS inbounds for Kolmar products.");
                                }
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not seed test WMS inbounds: {}", e.getMessage());
                        }

                        // Seed Kolmar channel specific claims (LOT-KOLMAR-001 이상 불량 유도)
                        try {
                                Integer claimKolmarCount = jdbcTemplate.queryForObject(
                                                "SELECT COUNT(*) FROM claims WHERE claim_number = 'CLM-20260725-701'",
                                                Integer.class);
                                if (claimKolmarCount == null || claimKolmarCount == 0) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO claims (claim_number, receipt_date, country, item_code, product_name, lot_number, manufacturer, occurrence_qty, primary_category, claim_content, quality_status, shared_with_manufacturer, is_deleted, created_at, updated_at, version) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                                                        "CLM-20260725-701", java.time.LocalDate.now(), "한국",
                                                        "KOLMAR-CH-GENERAL", "[일반] 한국콜마 에센스",
                                                        "LOT-KOLMAR-001", "한국콜마", 45, "용기불량", "펌프 작동 불량 및 노즐 막힘 현상",
                                                        "1. 클레임 접수", true);
                                        jdbcTemplate.update(
                                                        "INSERT INTO claims (claim_number, receipt_date, country, item_code, product_name, lot_number, manufacturer, occurrence_qty, primary_category, claim_content, quality_status, shared_with_manufacturer, is_deleted, created_at, updated_at, version) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                                                        "CLM-20260725-702", java.time.LocalDate.now(), "한국",
                                                        "KOLMAR-CH-OY", "[올리브영] 한국콜마 에센스",
                                                        "LOT-KOLMAR-001", "한국콜마", 35, "용기불량", "올리브영 기획 세트 펌프 압출 불량",
                                                        "1. 클레임 접수", true);
                                        jdbcTemplate.update(
                                                        "INSERT INTO claims (claim_number, receipt_date, country, item_code, product_name, lot_number, manufacturer, occurrence_qty, primary_category, claim_content, quality_status, shared_with_manufacturer, is_deleted, created_at, updated_at, version) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                                                        "CLM-20260725-703", java.time.LocalDate.now(), "한국",
                                                        "KOLMAR-CH-PX", "[군마트] 한국콜마 에센스",
                                                        "LOT-KOLMAR-002", "한국콜마", 2, "포장불량", "단상자 미세 찌그러짐", "1. 클레임 접수",
                                                        true);
                                        log.info(">>>> [SYSTEM INIT] Seeded 3 channel claims for Kolmar products.");
                                }
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not seed Kolmar channel claims: {}", e.getMessage());
                        }

                        // Seed WMS Inbounds & Claims for PRD-2026-002 (안티에이징 세럼 30ml)
                        try {
                                Integer inboundPrd2Count = jdbcTemplate.queryForObject(
                                                "SELECT COUNT(*) FROM wms_inbound WHERE grn_number = 'GRN-20260726-001'",
                                                Integer.class);
                                if (inboundPrd2Count == null || inboundPrd2Count == 0) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260726-001', 'PRD-2026-002', '안티에이징 세럼 30ml', 500, '한국콜마', CURRENT_TIMESTAMP, 'LOT-202607A', false, CURRENT_TIMESTAMP)");
                                        jdbcTemplate.update(
                                                        "INSERT INTO wms_inbound (grn_number, item_code, product_name, quantity, manufacturer, inbound_date, lot_number, is_deleted, last_modified_at) "
                                                                        +
                                                                        "VALUES ('GRN-20260726-002', 'PRD-2026-002', '안티에이징 세럼 30ml', 400, '한국콜마', CURRENT_TIMESTAMP, 'LOT-202607B', false, CURRENT_TIMESTAMP)");
                                        jdbcTemplate.update(
                                                        "INSERT INTO claims (claim_number, receipt_date, country, item_code, product_name, lot_number, manufacturer, occurrence_qty, primary_category, claim_content, quality_status, shared_with_manufacturer, is_deleted, created_at, updated_at, version) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                                                        "CLM-20260726-801", java.time.LocalDate.now(), "한국",
                                                        "PRD-2026-002", "안티에이징 세럼 30ml",
                                                        "LOT-202607A", "한국콜마", 3, "내용물불량", "내용물 미세 변색 보고", "1. 클레임 접수",
                                                        true);
                                        jdbcTemplate.update(
                                                        "INSERT INTO claims (claim_number, receipt_date, country, item_code, product_name, lot_number, manufacturer, occurrence_qty, primary_category, claim_content, quality_status, shared_with_manufacturer, is_deleted, created_at, updated_at, version) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                                                        "CLM-20260726-802", java.time.LocalDate.now(), "한국",
                                                        "PRD-2026-002", "안티에이징 세럼 30ml",
                                                        "LOT-202607B", "한국콜마", 1, "포장불량", "펌프 스티커 미세 비뚤어짐", "1. 클레임 접수",
                                                        true);
                                        log.info(">>>> [SYSTEM INIT] Seeded WMS inbounds and claims for PRD-2026-002.");
                                }
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Could not seed WMS inbounds/claims for PRD-2026-002: {}",
                                                e.getMessage());
                        }

                        // [보정] 모든 인서트 완료 후 version 컬럼이 NULL인 데이터들을 최종적으로 0으로 덮어씀 (Optimistic Locking
                        // 방어)
                        try {
                                jdbcTemplate.update("UPDATE claims SET version = 0 WHERE version IS NULL");
                                jdbcTemplate.update("UPDATE products SET version = 0 WHERE version IS NULL");
                                log.info(">>>> [SYSTEM INIT] Post-seed version column check/repair completed.");
                        } catch (Exception e) {
                                log.warn(">>>> [SYSTEM INIT] Post-seed version check failed: {}", e.getMessage());
                        }
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] Could not seed dummy products: {}", e.getMessage());
                }
        }

        private void seedSalesChannels() {
                log.info(">>>> [SYSTEM INIT] Checking & Seeding Sales Channels with full packaging rules...");
                try {
                        jdbcTemplate
                                        .execute("ALTER TABLE sales_channels ADD COLUMN IF NOT EXISTS is_deleted BOOLEAN DEFAULT FALSE");
                        jdbcTemplate.execute("UPDATE sales_channels SET is_deleted = FALSE WHERE is_deleted IS NULL");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] is_deleted column check/add/update failed: {}", e.getMessage());
                }
                Object[][] channels = {
                                { "일반(GENERAL)", "GENERAL", "국내 일반 공용 채널", "아주팔레트", "아주팔레트 (1,100 x 1,100 mm)", false,
                                                1500, false,
                                                "YYYYMMDD까지", "1. 사용기한 착인 또는 압인 시 'EXP YYYYMMDD까지' 기재" },
                                { "올리브영(OY)", "OY", "CJ 올리브영 유통", "아주팔레트", "아주팔레트 (1,100 x 1,100 mm)", false, 1050,
                                                false, "YYYYMMDD까지",
                                                "1. 인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지\n2. 아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요 (부직포, 발포지, 폐지, 신문지 등 사용 금지)\n3. 사용기한 착인 또는 압인 시 'EXP YYYYMMDD까지' 기재\n4. 인박스 현품표 사용 시 '바코드' 미기재 필수" },
                                { "군마트(PX)", "PX", "군부대 PX/마트 유통", "아주팔레트", "아주팔레트 (1,100 x 1,100 mm)", false, 1050,
                                                false,
                                                "YYYYMMDD까지",
                                                "1. 용기 및 단상자에 군마트용 문구 기재 확인 필수\n2. 아웃박스 바코드 별도 운영 -> 반드시 확인 후 아웃박스 현품표에 아웃박스 바코드 기재 필요\n3. 사용기한 착인 또는 압인 시 'EXP YYYYMMDD까지' 기재" },
                                { "일본/온라인(JP/ON)", "JP-ON", "일본 온라인 유통", "아주팔레트", "아주팔레트 (1,100 x 1,100 mm)", false,
                                                1500, false,
                                                "YYYYMMDD까지",
                                                "1. 7매 마스크 품목에 한해 제조번호만 압인하며, 사용기한 압인 금지\n2. 사용기한 착인 또는 압인 시 'EXP YYYYMMDD까지' 기재" },
                                { "일본/오프라인(JP/OFF)", "JP-OFF", "일본 오프라인 유통", "수출용 검은색 일회용 팔레트",
                                                "수출용 검은색 일회용 팔레트 (1,100 x 1,100 mm)",
                                                false, 1500, true, "표기금지",
                                                "1. 전 품목 사용기한 착인 또는 압인 금지, 제조번호만 착인 또는 압인\n2. 일문 패키지\n3. 인박스, 아웃박스, 팔레트 현품표에 사용기한 기재 금지\n4. 인박스(+현품표) 필수\n5. 기획세트의 경우, 모든 구성품의 로트 착인하며, 인박스, 아웃박스, 팔레트 현품표에도 모든 구성품의 로트 착인" },
                                { "일본/아마존(JP/AMZ)", "JP-AMZ", "일본 아마존 온라인", "수출용 검은색 일회용 팔레트",
                                                "수출용 검은색 일회용 팔레트 (1,100 x 1,100 mm)",
                                                false, 1500, true, "MM-DD-YYYY",
                                                "1. 일문 패키지 + AMZ바코드(X바코드)\n2. 7매 마스크 품목의 경우, 지퍼백 포장 시 주의사항 문구 '※ご注意ください※\nこのビニール袋には、7枚入りマスクパック가 [7袋]入っています。\n出荷時は[1袋ずつ] 取り出して出荷してください。' 표시 하고, 7매[7袋]와 1매입[1袋ずつ] 글자 굵게(bold) 필수 기재\n3. 사용기한 착인 또는 압인 시 'EXP MM-DD-YYYY' 기재" },
                                { "글로벌(GLB)", "GLB", "글로벌 유통", "수출용 검은색 일회용 팔레트", "수출용 검은색 일회용 팔레트 (1,100 x 1,100 mm)",
                                                false, 1500,
                                                true, "MM-DD-YYYY", "1. 사용기한 착인 또는 압인 시 'EXP MM-DD-YYYY' 기재" },
                                { "미국/아마존(US/AMZ)", "US-AMZ", "미국 아마존 온라인", "수출용 검은색 일회용 팔레트",
                                                "수출용 검은색 일회용 팔레트 (1,100 x 1,100 mm)",
                                                true, 1500, true, "MM-DD-YYYY",
                                                "1. AMZ바코드(X바코드) 확인 필수\n2. 사용기한 착인 또는 압인 시 'EXP MM-DD-YYYY' 기재" },
                                { "유럽(EU)", "EU", "유럽 글로벌 유통", "수출용 검은색 일회용 팔레트", "수출용 검은색 일회용 팔레트 (1,100 x 1,100 mm)",
                                                true, 1500,
                                                true, "DDMMYYYY", "1. 사용기한 착인 또는 압인 시 'EXP DDMMYYYY' 기재" },
                                { "올리브영/역직구(OY/US)", "OY-US", "올리브영 미국", "수출용 검은색 일회용 팔레트",
                                                "수출용 검은색 일회용 팔레트 (1,100 x 1,100 mm)", false,
                                                1500, true, "YYYYMMDD까지",
                                                "1. 인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지\n2. 아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요 (부직포, 발포지, 폐지, 신문지 등 사용 금지)\n3. 사용기한 착인 또는 압인 시 'EXP YYYYMMDD까지' 기재\n4. 인박스 현품표 사용 시 '바코드' 미기재 필수" },
                                { "유럽/아마존(EU/AMZ)", "EU-AMZ", "유럽 아마존 온라인", "수출용 목재 팔렛트",
                                                "수출용 목재 팔렛트(1219*1016*120) - 바닥보드 5개 / 훈증처리(GMA) 필수", true, 1500, true,
                                                "DDMMYYYY",
                                                "1. AMZ바코드(X바코드) 확인 필수\n2. 사용기한 착인 또는 압인 시 'EXP DDMMYYYY' 기재" },
                                { "미국/OTC(OTC)", "OTC", "OTC 약국/드러그스토어", "수출용 목재 팔렛트",
                                                "국내 생산 : 수출용 검은색 일회용 팔레트 (1,100 x 1,100 mm) / 미국 생산 : 수출용 목재 팔렛트(1219*1016*120) - 바닥보드 5개 / 훈증처리(GMA) 필수",
                                                false, 1500, true, "YYYY-MM", "1. 사용기한 착인 또는 압인 시 'EXP  YYYY-MM' 기재" },
                                { "할랄(HALAL)", "HALAL", "할랄 인증 유통", "수출용 검은색 일회용 팔레트",
                                                "수출용 검은색 일회용 팔레트 (1,100 x 1,100 mm)", true, 1500,
                                                true, "(미정)", "신설 예정" }
                };

                for (Object[] ch : channels) {
                        String name = (String) ch[0];
                        String code = (String) ch[1];
                        String desc = (String) ch[2];
                        String pType = (String) ch[3];
                        String pSpec = (String) ch[4];
                        Boolean stickerReq = (Boolean) ch[5];
                        Integer heightLimit = (Integer) ch[6];
                        Boolean padReq = (Boolean) ch[7];
                        String expFormat = (String) ch[8];
                        String notes = (String) ch[9];

                        String inboxFmt = null;
                        String outboxFmt = null;
                        String palletFmt = null;

                        if (!code.equalsIgnoreCase("JP-OFF") && !name.contains("오프라인")) {
                                if (code.equalsIgnoreCase("EU") || code.equalsIgnoreCase("EU-AMZ")
                                                || name.contains("유럽")) {
                                        inboxFmt = "제조일자 (Mfg. Date): DD.MM.YYYY\n사용기한 (Exp. Date): DD.MM.YYYY까지";
                                        outboxFmt = "제조일자 (Mfg. Date): DD.MM.YYYY\n사용기한 (Exp. Date): DD.MM.YYYY까지";
                                        palletFmt = "제조일자 (Mfg. Date): DD.MM.YYYY\n사용기한 (Exp. Date): DD.MM.YYYY까지";
                                        expFormat = "DD.MM.YYYY까지";
                                } else if (code.equalsIgnoreCase("JP-ON") || code.equalsIgnoreCase("JP-AMZ")
                                                || code.equalsIgnoreCase("GLB") || code.equalsIgnoreCase("US-AMZ")
                                                || code.equalsIgnoreCase("OTC") || name.contains("온라인")
                                                || name.contains("글로벌")
                                                || name.contains("미국") || name.contains("OTC")) {
                                        inboxFmt = "제조일자 (Mfg. Date): MM-DD-YYYY\n사용기한 (Exp. Date): MM-DD-YYYY까지";
                                        outboxFmt = "제조일자 (Mfg. Date): MM-DD-YYYY\n사용기한 (Exp. Date): MM-DD-YYYY까지";
                                        palletFmt = "제조일자 (Mfg. Date): MM-DD-YYYY\n사용기한 (Exp. Date): MM-DD-YYYY까지";
                                        expFormat = "MM-DD-YYYY까지";
                                } else {
                                        inboxFmt = "제조일자 (Mfg. Date): YYYY.MM.DD\n사용기한 (Exp. Date): YYYY.MM.DD까지";
                                        outboxFmt = "제조일자 (Mfg. Date): YYYY.MM.DD\n사용기한 (Exp. Date): YYYY.MM.DD까지";
                                        palletFmt = "제조일자 (Mfg. Date): YYYY.MM.DD\n사용기한 (Exp. Date): YYYY.MM.DD까지";
                                        expFormat = "YYYY.MM.DD까지";
                                }
                        }

                        SalesChannel channel = salesChannelRepository.findByName(name).orElse(null);
                        if (channel == null) {
                                channel = SalesChannel.builder()
                                                .name(name)
                                                .channelCode(code)
                                                .description(desc)
                                                .palletType(pType)
                                                .palletSpec(pSpec)
                                                .channelStickerRequired(stickerReq)
                                                .maxStackHeightMm(heightLimit)
                                                .padAndFrameRequired(padReq)
                                                .expDateFormat(expFormat)
                                                .inboxDateFormat(inboxFmt)
                                                .outboxDateFormat(outboxFmt)
                                                .palletDateFormat(palletFmt)
                                                .specialNotes(notes)
                                                .active(true)
                                                .updatedBy("system")
                                                .build();
                                salesChannelRepository.save(channel);
                                log.info(">>>> [SYSTEM INIT] Seeded New Sales Channel: {}", name);
                        } else {
                                if (inboxFmt != null) {
                                        channel.setInboxDateFormat(inboxFmt);
                                        channel.setOutboxDateFormat(outboxFmt);
                                        channel.setPalletDateFormat(palletFmt);
                                        channel.setExpDateFormat(expFormat);
                                        salesChannelRepository.save(channel);
                                }
                        }
                }
        }

        private void seedNotificationSettings() {
                log.info(">>>> [SYSTEM INIT] Seeding Notification Settings rules...");
                try {
                        jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS notification_settings (" +
                                        "id BIGSERIAL PRIMARY KEY, " +
                                        "event_type VARCHAR(100) NOT NULL UNIQUE, " +
                                        "display_name VARCHAR(255) NOT NULL, " +
                                        "description VARCHAR(1000), " +
                                        "source_domain VARCHAR(100), " +
                                        "source_action VARCHAR(50) DEFAULT 'CREATE', " +
                                        "target_roles VARCHAR(500)" +
                                        ")");

                        try {
                                jdbcTemplate.execute(
                                                "ALTER TABLE notification_settings ADD COLUMN IF NOT EXISTS description VARCHAR(1000)");
                        } catch (Exception ex) {
                                // Ignore if already exists in target H2 database
                        }
                        try {
                                jdbcTemplate.execute(
                                                "ALTER TABLE notification_settings ADD COLUMN IF NOT EXISTS source_domain VARCHAR(100)");
                                jdbcTemplate.execute(
                                                "ALTER TABLE notification_settings ADD COLUMN IF NOT EXISTS source_action VARCHAR(50) DEFAULT 'CREATE'");
                        } catch (Exception ex) {
                                // Ignore
                        }

                        String[][] settings = {
                                        { "MFR_SUBMIT_CAPA", "제조사 대책서 제출", "제조사에서 재발방지 대책 조치 결과를 수립하여 제출했을 때 발생합니다.",
                                                        "CLAIM", "UPDATE",
                                                        "ROLE_QUALITY,ROLE_RESPONSIBLE_SALES,ROLE_ADMIN" },
                                        { "NEW_CLAIM_SHARE", "신규 클레임 공유", "품질담당자가 신규 클레임을 등록하고 제조사에 공유했을 때 발생합니다.",
                                                        "CLAIM", "CREATE",
                                                        "ROLE_MANUFACTURER" },
                                        { "RE_REQUEST_CAPA", "대책 재요청 (반려)",
                                                        "제조사가 제출한 대책이 미흡하여 재발방지 대책을 다시 수립하라고 요청했을 때 발생합니다.", "CLAIM",
                                                        "UPDATE", "ROLE_MANUFACTURER" },
                                        { "NEW_AUDIT", "신규 생산감사 통보", "품질팀에서 신규 생산감사 일정을 수립하여 공유했을 때 발생합니다.", "AUDIT",
                                                        "CREATE",
                                                        "ROLE_MANUFACTURER" }
                        };

                        for (String[] setting : settings) {
                                Integer exists = jdbcTemplate.queryForObject(
                                                "SELECT COUNT(*) FROM notification_settings WHERE event_type = ?",
                                                Integer.class, setting[0]);
                                if (exists == 0) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO notification_settings (event_type, display_name, description, source_domain, source_action, target_roles) VALUES (?, ?, ?, ?, ?, ?)",
                                                        setting[0], setting[1], setting[2], setting[3], setting[4],
                                                        setting[5]);
                                } else {
                                        jdbcTemplate.update(
                                                        "UPDATE notification_settings SET description = ?, source_domain = ?, source_action = ? WHERE event_type = ?",
                                                        setting[2], setting[3], setting[4], setting[0]);
                                }
                        }
                        log.info(">>>> [SYSTEM INIT] Notification Settings seeded successfully.");
                } catch (Exception e) {
                        log.error(">>>> [SYSTEM INIT] [ERROR] Failed to seed notification settings: {}", e.getMessage(),
                                        e);
                }

                seedChannelNoteCategoriesAndNotes();
        }

        private void seedChannelNoteCategoriesAndNotes() {
                try {
                        log.info(">>>> [SYSTEM INIT] Starting seedChannelNoteCategoriesAndNotes...");

                        // 1. 카테고리 시드 생성 (채널 스티커 / 바코드 부착 규정 / 아웃박스 바코드 부착 규정 분리)
                        Object[][] categories = new Object[][] {
                                        { "INBOX_USAGE", "인박스 사용 규정", 1 },
                                        { "OUTBOX_VOID_FILL", "아웃박스 완충재/빈공간 처리", 2 },
                                        { "EXPIRY_MARKING", "사용기한 착인/압인 기준", 3 },
                                        { "LABEL_CARD_MARKING", "현품표 표기 규정", 4 },
                                        { "PACKAGE_LANGUAGE", "패키지 언어/표기 규정", 5 },
                                        { "GIFT_SET_LOT_MARKING", "기획세트 로트 착인 규정", 6 },
                                        { "CHANNEL_STICKER", "채널 스티커 부착 규정", 7 },
                                        { "BARCODE_ATTACHMENT", "인박스 바코드 부착 규정", 8 },
                                        { "OUTBOX_BARCODE_REQ", "아웃박스 바코드 부착 규정", 9 },
                                        { "ETC", "기타 특이사항", 10 }
                        };

                        for (Object[] cat : categories) {
                                String key = (String) cat[0];
                                String label = (String) cat[1];
                                Integer order = (Integer) cat[2];

                                var existingOpt = categoryRepository.findByCategoryKey(key);
                                if (existingOpt.isEmpty()) {
                                        categoryRepository.save(com.example.ims.entity.ChannelNoteCategory.builder()
                                                        .categoryKey(key)
                                                        .categoryLabel(label)
                                                        .displayOrder(order)
                                                        .isActive(true)
                                                        .build());
                                } else {
                                        var existing = existingOpt.get();
                                        existing.setCategoryLabel(label);
                                        existing.setDisplayOrder(order);
                                        categoryRepository.save(existing);
                                }
                        }

                        var catInbox = categoryRepository.findByCategoryKey("INBOX_USAGE").orElseThrow();
                        var catOutbox = categoryRepository.findByCategoryKey("OUTBOX_VOID_FILL").orElseThrow();
                        var catExpiry = categoryRepository.findByCategoryKey("EXPIRY_MARKING").orElseThrow();
                        var catLabelCard = categoryRepository.findByCategoryKey("LABEL_CARD_MARKING").orElseThrow();
                        var catPkgLang = categoryRepository.findByCategoryKey("PACKAGE_LANGUAGE").orElseThrow();
                        var catGiftLot = categoryRepository.findByCategoryKey("GIFT_SET_LOT_MARKING").orElseThrow();
                        var catSticker = categoryRepository.findByCategoryKey("CHANNEL_STICKER").orElseThrow();
                        var catBarcode = categoryRepository.findByCategoryKey("BARCODE_ATTACHMENT").orElseThrow();
                        var catOutboxBarcode = categoryRepository.findByCategoryKey("OUTBOX_BARCODE_REQ").orElseThrow();
                        var catEtc = categoryRepository.findByCategoryKey("ETC").orElseThrow();

                        // 2. 전체 채널 조회 및 바코드 부착 규정 기본값 & PX 전용 설정
                        var channels = salesChannelRepository.findAll();
                        for (var ch : channels) {
                                String code = ch.getChannelCode() != null ? ch.getChannelCode().toUpperCase() : "";
                                String name = ch.getName() != null ? ch.getName() : "";

                                // 모든 채널 기본 바코드 부착 규정
                                saveOrUpdateNote(ch, catBarcode, "아웃박스 현품표, 팔레트 현품표, 바코드 라벨에 부착 필수");

                                if (code.contains("PX") || name.contains("PX") || name.contains("군납")) {
                                        // PX 전용 아웃박스 바코드 부착 필수
                                        saveOrUpdateNote(ch, catOutboxBarcode, "아웃박스 바코드 부착 필수");
                                }

                                if (code.contains("OY") || name.contains("올리브영")) {
                                        // OY 매핑 (4개 항목 정확 원문)
                                        saveOrUpdateNote(ch, catInbox, "인박스 사용 시 B형 인박스 사용, 인박스에 박스 테이프 부착 금지");
                                        saveOrUpdateNote(ch, catOutbox,
                                                        "아웃박스 포장 중 단상자 POP 등으로 빈공간 발생 시 비닐 에어캡으로 공간 완충 필요 (부직포, 발포지, 폐지, 신문지 등 사용 금지)");
                                        saveOrUpdateNote(ch, catExpiry, "사용기한 착인 또는 압인 시 'EXP YYYYMMDD까지' 기재");
                                        saveOrUpdateNote(ch, catLabelCard, "인박스 현품표 사용 시 '바코드' 미기재 필수");
                                } else if (code.contains("JP-OFF") || (name.contains("일본") && name.contains("오프라인"))) {
                                        // JP-OFF 매핑 (5개 항목 정확 원문)
                                        saveOrUpdateNote(ch, catInbox, "인박스(+현품표) 필수");
                                        saveOrUpdateNote(ch, catExpiry, "전 품목 사용기한 착인 또는 압인 금지, 제조번호만 착인 또는 압인");
                                        saveOrUpdateNote(ch, catLabelCard, "인박스, 아웃박스, 팔레트 현품표에 사용기한 기재 금지");
                                        saveOrUpdateNote(ch, catPkgLang, "일문 패키지");
                                        saveOrUpdateNote(ch, catGiftLot,
                                                        "기획세트의 경우, 모든 구성품의 로트 착인하며, 인박스, 아웃박스, 팔레트 현품표에도 모든 구성품의 로트 착인");
                                } else {
                                        // 기타 채널: 기존 specialNotes 통짜 원문을 문장/라인별로 분석하여 8개 항목으로 자동 이관 정리
                                        if (ch.getSpecialNotes() != null && !ch.getSpecialNotes().trim().isEmpty()) {
                                                String rawNotes = ch.getSpecialNotes().trim();
                                                String[] lines = rawNotes.split("\n");

                                                for (String line : lines) {
                                                        String trimmed = line.trim();
                                                        if (trimmed.isEmpty())
                                                                continue;

                                                        if (trimmed.contains("인박스") || trimmed.contains("내포장")) {
                                                                appendOrCreateNote(ch, catInbox, trimmed);
                                                        } else if (trimmed.contains("아웃박스") || trimmed.contains("완충")
                                                                        || trimmed.contains("에어캡")
                                                                        || trimmed.contains("빈공간")) {
                                                                appendOrCreateNote(ch, catOutbox, trimmed);
                                                        } else if (trimmed.contains("사용기한") || trimmed.contains("EXP")
                                                                        || trimmed.contains("착인")
                                                                        || trimmed.contains("압인")) {
                                                                appendOrCreateNote(ch, catExpiry, trimmed);
                                                        } else if (trimmed.contains("현품표") || trimmed.contains("라벨표")) {
                                                                appendOrCreateNote(ch, catLabelCard, trimmed);
                                                        } else if (trimmed.contains("패키지") || trimmed.contains("언어")
                                                                        || trimmed.contains("일문")
                                                                        || trimmed.contains("영문")) {
                                                                appendOrCreateNote(ch, catPkgLang, trimmed);
                                                        } else if (trimmed.contains("기획") || trimmed.contains("로트")) {
                                                                appendOrCreateNote(ch, catGiftLot, trimmed);
                                                        } else if (trimmed.contains("스티커") || trimmed.contains("바코드")
                                                                        || trimmed.contains("물류")) {
                                                                appendOrCreateNote(ch, catSticker, trimmed);
                                                        } else {
                                                                appendOrCreateNote(ch, catEtc, trimmed);
                                                        }
                                                }
                                        }
                                }
                                // 이관 완료 후 레거시 통짜 specialNotes 컬럼 완전 삭제/초기화
                                ch.setSpecialNotes(null);
                                salesChannelRepository.save(ch);
                        }
                        log.info(
                                        ">>>> [SYSTEM INIT] All channel legacy specialNotes mapped to 8 categories and legacy field cleared successfully.");
                } catch (Exception e) {
                        log.error(">>>> [SYSTEM INIT] [ERROR] Failed to seed channel notes: {}", e.getMessage(), e);
                }
        }

        private void appendOrCreateNote(com.example.ims.entity.SalesChannel ch,
                        com.example.ims.entity.ChannelNoteCategory cat, String lineContent) {
                var existing = noteRepository.findByChannelIdAndCategoryId(ch.getId(), cat.getId());
                if (existing.isPresent()) {
                        var note = existing.get();
                        if (note.getNoteContent() == null || note.getNoteContent().trim().isEmpty()) {
                                note.setNoteContent(lineContent);
                        } else if (!note.getNoteContent().contains(lineContent)) {
                                note.setNoteContent(note.getNoteContent() + "\n" + lineContent);
                        }
                        noteRepository.save(note);
                } else {
                        noteRepository.save(com.example.ims.entity.ChannelSpecialNote.builder()
                                        .channel(ch)
                                        .category(cat)
                                        .noteContent(lineContent)
                                        .updatedBy("MIGRATION")
                                        .build());
                }
        }

        private void saveOrUpdateNote(com.example.ims.entity.SalesChannel ch,
                        com.example.ims.entity.ChannelNoteCategory cat, String content) {
                var existing = noteRepository.findByChannelIdAndCategoryId(ch.getId(), cat.getId());
                if (existing.isPresent()) {
                        var note = existing.get();
                        note.setNoteContent(content);
                        noteRepository.save(note);
                } else {
                        noteRepository.save(com.example.ims.entity.ChannelSpecialNote.builder()
                                        .channel(ch)
                                        .category(cat)
                                        .noteContent(content)
                                        .updatedBy("SYSTEM_INIT")
                                        .build());
                }
        }

        private void seedSampleBomMaterials() {
                try {
                        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM master_packaging_materials",
                                        Integer.class);
                        if (count != null && count > 0) {
                                log.info(
                                                ">>>> [SYSTEM INIT] Master packaging materials already present ({} records). Skipping sample seeding.",
                                                count);
                                return;
                        }

                        log.info(">>>> [SYSTEM INIT] Seeding standard sample BOM packaging materials...");

                        // [1] 250mL PET 용기 기준 부자재 풀
                        insertSampleMaterialIfNotExists("MAT-CNT-0001", "250mL 투명 PET 원형 보틀", "용기", "PET병",
                                        "PET (단일수지)", "PET",
                                        28.5, 350.0, "Ø55 × 145mm (24/410)", "(주)삼화패키징");
                        insertSampleMaterialIfNotExists("MAT-CAP-0001", "24파이 플립 원터치캡 (화이트)", "캡·펌프", "원터치캡",
                                        "PP (단일수지)", "PP",
                                        4.2, 200.0, "24/410 Ø27 × 22mm", "(주)우성플라테크");
                        insertSampleMaterialIfNotExists("MAT-BOX-0001", "250mL 원형용기 단상자 CCP 350g", "단상자·라벨", "단상자(CCP)",
                                        "CCP 350g/m²", "CCP", 18.0, 400.0, "58 × 58 × 150mm", "(주)신우지앤피");
                        insertSampleMaterialIfNotExists("MAT-BOX-0002", "250mL 보틀 전면 방수 유포지 라벨", "단상자·라벨", "수축/점착 라벨",
                                        "PP 유포지 (방수코팅)", "PP 유포지", 1.2, 50.0, "120 × 90mm", "태양라벨인쇄");
                        insertSampleMaterialIfNotExists("MAT-SHP-0001", "250mL 10구 골판지 인박스", "인박스·아웃박스", "인박스(골판지)",
                                        "E골(골판지)",
                                        "골판지", 85.0, 1500.0, "295 × 120 × 155mm", "(주)대양제지");
                        insertSampleMaterialIfNotExists("MAT-SHP-0002", "250mL 40개입 표준 골판지 아웃박스", "인박스·아웃박스",
                                        "아웃박스(골판지)",
                                        "A골(골판지 DW)", "골판지", 420.0, 4500.0, "605 × 255 × 325mm", "(주)대양제지");

                        // [2] 30mL 초자 유리병 스포이드 세럼 기준 부자재 풀
                        insertSampleMaterialIfNotExists("MAT-CNT-0002", "30mL 앰플용 초자 유리병 (투명)", "용기", "초자(유리)",
                                        "유리(Glass)", "유리",
                                        62.0, 1200.0, "Ø38 × 78mm (18/415)", "(주)연우패키지");
                        insertSampleMaterialIfNotExists("MAT-CAP-0002", "18파이 NBR 고무 스포이드 캡", "캡·펌프", "스포이드(드로퍼)",
                                        "PP + NBR 고무 + 유리관 (복합재질)", "복합재질", 8.5, 300.0, "18/415 Ø22 × 82mm", "(주)진코스텍");
                        insertSampleMaterialIfNotExists("MAT-BOX-0003", "30mL 앰플 단상자 로얄아이보리 350g", "단상자·라벨", "단상자(RIV)",
                                        "RIV 350g/m²", "RIV", 12.5, 380.0, "42 × 42 × 85mm", "(주)신우지앤피");
                        insertSampleMaterialIfNotExists("MAT-BOX-0004", "30mL 앰플 배면 투명 라벨", "단상자·라벨", "수축/점착 라벨",
                                        "투명 PET지", "PET",
                                        0.6, 30.0, "80 × 45mm", "태양라벨인쇄");
                        insertSampleMaterialIfNotExists("MAT-SHP-0003", "30mL 50개입 완충 일체형 아웃박스", "인박스·아웃박스",
                                        "아웃박스(골판지)",
                                        "B골(골판지 SW)", "골판지", 280.0, 3000.0, "440 × 225 × 190mm", "(주)대양제지");

                        // [3] 공용 부속품(완충재 / 방습제)
                        insertSampleMaterialIfNotExists("MAT-ETC-0001", "PE 에어캡 완충 패드", "부속품", "완충재(에어캡, 패드)", "LDPE",
                                        "LDPE", 6.5,
                                        80.0, "300 × 300mm 2겹", "(주)에어플러스");
                        insertSampleMaterialIfNotExists("MAT-ETC-0002", "실리카겔 방습제 1g", "부속품", "기타 부속품", "실리카겔 / 부직포",
                                        "실리카겔", 1.0,
                                        100.0, "40 × 30mm", "(주)데시칸트코리아");

                        log.info(">>>> [SYSTEM INIT] Sample BOM packaging materials seeded successfully.");
                } catch (Exception e) {
                        log.warn(">>>> [SYSTEM INIT] Sample BOM materials seeding skipped or failed: {}",
                                        e.getMessage());
                }
        }

        private void insertSampleMaterialIfNotExists(String bomCode, String componentName, String type,
                        String detailedType,
                        String detailedMaterial, String material, Double weight, Double thickness,
                        String specification, String manufacturer) {
                String sql = "INSERT INTO master_packaging_materials (bom_code, component_name, type, detailed_type, detailed_material, material, weight, thickness, specification, manufacturer, is_multi_layer, created_at) "
                                +
                                "SELECT ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, false, CURRENT_TIMESTAMP " +
                                "WHERE NOT EXISTS (SELECT 1 FROM master_packaging_materials WHERE bom_code = ?)";
                jdbcTemplate.update(sql, bomCode, componentName, type, detailedType, detailedMaterial, material, weight,
                                thickness, specification, manufacturer, bomCode);
        }

        /**
         * [고도화] 마스터 제품의 BOM(포장사양서 사양 및 구성품, 전성분 배합비 100%)과 기획세트 품목들의 상세정보(구성품, 규격,
         * 박스/팔레트)를 완벽하게 자동 구축/채움.
         */
        private void seedMasterProductBomsAndPlanningSets() {
                log.info(">>>> [SYSTEM INIT] Starting seedMasterProductBomsAndPlanningSets...");
                try {
                        Long brandId = jdbcTemplate
                                        .query("SELECT id FROM brands WHERE name = '아누아' LIMIT 1",
                                                        (rs, rowNum) -> rs.getLong(1))
                                        .stream()
                                        .findFirst().orElse(null);
                        if (brandId == null) {
                                brandId = jdbcTemplate
                                                .query("SELECT id FROM brands LIMIT 1", (rs, rowNum) -> rs.getLong(1))
                                                .stream()
                                                .findFirst().orElse(null);
                        }
                        Long mfrId = jdbcTemplate
                                        .query("SELECT id FROM manufacturers WHERE name = '한국콜마' LIMIT 1",
                                                        (rs, rowNum) -> rs.getLong(1))
                                        .stream().findFirst().orElse(null);
                        if (mfrId == null) {
                                mfrId = jdbcTemplate
                                                .query("SELECT id FROM manufacturers LIMIT 1",
                                                                (rs, rowNum) -> rs.getLong(1))
                                                .stream().findFirst().orElse(null);
                        }

                        // =========================================================================
                        // 1. 마스터 제품 1: PARENT-001 ([기준 마스터] 프리미엄 센텔라 수분 크림) BOM & 성분 완성
                        // =========================================================================
                        Long parentProdId = jdbcTemplate
                                        .query("SELECT id FROM products WHERE item_code = 'PARENT-001' LIMIT 1",
                                                        (rs, rowNum) -> rs.getLong(1))
                                        .stream().findFirst().orElse(null);
                        if (parentProdId != null) {
                                // 포장사양서 ID 목록 조회
                                var specIds = jdbcTemplate.queryForList(
                                                "SELECT id FROM packaging_specifications WHERE product_id = ?",
                                                Long.class, parentProdId);
                                for (Long specId : specIds) {
                                        // 1-1. packaging_spec_components 테이블에 7종 부자재 BOM 채우기
                                        jdbcTemplate.update("DELETE FROM packaging_spec_components WHERE spec_id = ?",
                                                        specId);

                                        Object[][] p1Components = new Object[][] {
                                                        { "MAT-CNT-0001", "250mL 투명 PET 원형 보틀", "[용기/PET병] PET (단일수지)",
                                                                        "Ø55 × 145mm (24/410)",
                                                                        28.5, 1, "(주)삼화패키징", "친환경 투명 단일재질 적용" },
                                                        { "MAT-CAP-0001", "24파이 플립 원터치캡 (화이트)", "[캡·펌프/원터치캡] PP (단일수지)",
                                                                        "24/410 Ø27 × 22mm", 4.2,
                                                                        1, "(주)우성플라테크", "누액 방지 2중 실링 구조" },
                                                        { "MAT-BOX-0001", "250mL 원형용기 단상자 CCP 350g",
                                                                        "[단상자·라벨/단상자(CCP)] CCP 350g/m²",
                                                                        "58 × 58 × 150mm", 18.0, 1, "(주)신우지앤피",
                                                                        "FSC 인증 친환경 지류 및 대두유 잉크 4도 인쇄" },
                                                        { "MAT-BOX-0002", "250mL 보틀 전면 방수 유포지 라벨",
                                                                        "[단상자·라벨/수축/점착 라벨] PP 유포지 (방수코팅)", "120 × 90mm",
                                                                        1.2, 1, "태양라벨인쇄", "수분 접촉 시 들뜸 방지 코팅" },
                                                        { "MAT-ETC-0001", "PE 에어캡 완충 패드", "[부속품/완충재(에어캡, 패드)] LDPE",
                                                                        "300 × 300mm 2겹", 6.5, 1,
                                                                        "(주)에어플러스", "용기 스크래치 방지 완충재" },
                                                        { "MAT-SHP-0001", "250mL 10구 골판지 인박스",
                                                                        "[인박스·아웃박스/인박스(골판지)] E골(골판지)",
                                                                        "295 × 120 × 155mm",
                                                                        85.0, 1, "(주)대양제지", "10개입 인박스 포장" },
                                                        { "MAT-SHP-0002", "250mL 40개입 표준 골판지 아웃박스",
                                                                        "[인박스·아웃박스/아웃박스(골판지)] A골(골판지 DW)",
                                                                        "605 × 255 × 325mm", 420.0, 1, "(주)대양제지",
                                                                        "40개입 표준 수출용 아웃박스" }
                                        };

                                        for (Object[] comp : p1Components) {
                                                jdbcTemplate.update(
                                                                "INSERT INTO packaging_spec_components (spec_id, bom_code, component_name, spec_details, size_dimension, weight, quantity, supplier, remarks) "
                                                                                +
                                                                                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                                                specId, comp[0], comp[1], comp[2], comp[3], comp[4],
                                                                comp[5], comp[6], comp[7]);
                                        }
                                }
                                log.info(">>>> [SYSTEM INIT] Seeded 7 BOM packaging spec components for PARENT-001 across all specs.");

                                // 1-2. product_ingredients 전성분 9종 (배합비율 100%) 등록
                                jdbcTemplate.update("DELETE FROM product_ingredients WHERE product_id = ?",
                                                parentProdId);
                                Object[][] p1Ingredients = new Object[][] {
                                                { "정제수", "Water", "65.5%", "WATER", null, "용제" },
                                                { "병풀추출물", "Centella Asiatica Extract", "15.0%",
                                                                "CENTELLA ASIATICA EXTRACT", null, "피부컨디셔닝제" },
                                                { "부틸렌글라이콜", "Butylene Glycol", "8.0%", "BUTYLENE GLYCOL", null,
                                                                "보습제" },
                                                { "글리세린", "Glycerin", "6.0%", "GLYCERIN", null, "보습제" },
                                                { "나이아신아마이드", "Niacinamide", "2.0%", "NIACINAMIDE", null, "미백기능성" },
                                                { "1,2-헥산다이올", "1,2-Hexanediol", "2.0%", "1,2-HEXANEDIOL", null,
                                                                "방부보조제" },
                                                { "세라마이드엔피", "Ceramide NP", "1.0%", "CERAMIDE NP", null, "피부장벽강화" },
                                                { "소듐하이알루로네이트", "Sodium Hyaluronate", "0.46%", "SODIUM HYALURONATE",
                                                                null, "수분공급" },
                                                { "아데노신", "Adenosine", "0.04%", "ADENOSINE", null, "주름개선기능성" }
                                };

                                for (Object[] ing : p1Ingredients) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO product_ingredients (product_id, kor_name, eng_name, content_percent, inci_name, allergen_mark, limit_class) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?)",
                                                        parentProdId, ing[0], ing[1], ing[2], ing[3], ing[4], ing[5]);
                                }

                                jdbcTemplate.update(
                                                "UPDATE products SET ingredients = '정제수(65.5%), 병풀추출물(15.0%), 부틸렌글라이콜(8.0%), 글리세린(6.0%), 나이아신아마이드(2.0%), 1,2-헥산다이올(2.0%), 세라마이드엔피(1.0%), 소듐하이알루로네이트(0.46%), 아데노신(0.04%)' WHERE id = ?",
                                                parentProdId);
                                log.info(">>>> [SYSTEM INIT] Seeded 9 ingredients for PARENT-001.");
                        }

                        // =========================================================================
                        // 2. 마스터 제품 2: KOLMAR-MASTER-001 ([마스터] 한국콜마 에센스) BOM & 성분 완성
                        // =========================================================================
                        Long kolmarProdId = jdbcTemplate
                                        .query("SELECT id FROM products WHERE item_code = 'KOLMAR-MASTER-001' LIMIT 1",
                                                        (rs, rowNum) -> rs.getLong(1))
                                        .stream().findFirst().orElse(null);
                        if (kolmarProdId != null) {
                                // 포장사양서 ID 조회 또는 생성
                                var specIds = jdbcTemplate.queryForList(
                                                "SELECT id FROM packaging_specifications WHERE product_id = ?",
                                                Long.class, kolmarProdId);
                                if (specIds.isEmpty()) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO packaging_specifications (product_id, barcode, lab_number, planner_name, designer_name, qc_name, management_type, barcode_manager, "
                                                                        +
                                                                        "marking_method, marking_standard, container_marking_display, container_marking_location, container_marking_text, container_marking_expiry_format, "
                                                                        +
                                                                        "unit_box_marking_display, unit_box_marking_location, unit_box_marking_text, unit_box_marking_expiry_format, "
                                                                        +
                                                                        "inbox_use_yn, inbox_packaging_type, inbox_tape_method, inbox_qty, inbox_size, inbox_material, "
                                                                        +
                                                                        "outbox_type, outbox_qty, outbox_size, outbox_material, outbox_channel_sticker_standard, outbox_cushioning_standard, pop_required_standard, "
                                                                        +
                                                                        "pallet_type_str, pallet_spec, pallet_height_limit, one_pallet_height, one_pallet_weight, pallet_precautions, remarks, is_deleted, created_at, last_modified_at, version) "
                                                                        +
                                                                        "VALUES (?, '8809998881023', 'LAB-2026-002', '이연구', '최디자인', '정품질', '러닝', '박바코드', "
                                                                        +
                                                                        "'인쇄', '표준 2줄 착인', '인쇄', '용기 하단 2줄 착인', 'LOT(제조번호)\nEXP YYYYMMDD 까지', 'YYYYMMDD', "
                                                                        +
                                                                        "'인쇄', '단상자 하단 2줄 착인', 'LOT(제조번호)\nEXP YYYYMMDD 까지', 'YYYYMMDD', "
                                                                        +
                                                                        "'O', 'A형 박스', '일자 테이핑(H)', 10, '200x300x120', 'SK.S.S.K.K', "
                                                                        +
                                                                        "'A형 박스', 40, '420x320x260', 'KLB.S.S.K.K', '채널 전용 스티커 부착 필수', '상단 에어캡 완충재 투입', 'POP 부착 필수', "
                                                                        +
                                                                        "'AJU 11형 플라스틱', '1100x1100x150', '1200', 1200.0, 220.0, '패드 및 각대 부착 필수', '한국콜마 에센스 표준 사양서', false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0)",
                                                        kolmarProdId);
                                        specIds = jdbcTemplate.queryForList(
                                                        "SELECT id FROM packaging_specifications WHERE product_id = ?",
                                                        Long.class, kolmarProdId);
                                }

                                for (Long specId : specIds) {
                                        jdbcTemplate.update("DELETE FROM packaging_spec_components WHERE spec_id = ?",
                                                        specId);
                                        Object[][] kolmarComponents = new Object[][] {
                                                        { "MAT-CNT-0002", "30mL 앰플용 초자 유리병 (투명)",
                                                                        "[용기/초자(유리)] 유리(Glass)", "Ø38 × 78mm (18/415)",
                                                                        62.0, 1, "(주)연우패키지", "내충격 강화 초자 유리 적용" },
                                                        { "MAT-CAP-0002", "18파이 NBR 고무 스포이드 캡",
                                                                        "[캡·펌프/스포이드(드로퍼)] PP + NBR 고무 + 유리관",
                                                                        "18/415 Ø22 × 82mm", 8.5, 1, "(주)진코스텍",
                                                                        "정밀 토출 드로퍼 설계" },
                                                        { "MAT-BOX-0003", "30mL 앰플 단상자 로얄아이보리 350g",
                                                                        "[단상자·라벨/단상자(RIV)] RIV 350g/m²",
                                                                        "42 × 42 × 85mm", 12.5, 1, "(주)신우지앤피",
                                                                        "유리병 파손 방지 2중 내벽 구조" },
                                                        { "MAT-BOX-0004", "30mL 앰플 배면 투명 라벨",
                                                                        "[단상자·라벨/수축/점착 라벨] 투명 PET지", "80 × 45mm", 0.6,
                                                                        1,
                                                                        "태양라벨인쇄", "투명 고접착 라벨" },
                                                        { "MAT-SHP-0003", "30mL 50개입 완충 일체형 아웃박스",
                                                                        "[인박스·아웃박스/아웃박스(골판지)] B골(골판지 SW)",
                                                                        "440 × 225 × 190mm", 280.0, 1, "(주)대양제지",
                                                                        "격자형 완충 패드 내장 아웃박스" }
                                        };

                                        for (Object[] comp : kolmarComponents) {
                                                jdbcTemplate.update(
                                                                "INSERT INTO packaging_spec_components (spec_id, bom_code, component_name, spec_details, size_dimension, weight, quantity, supplier, remarks) "
                                                                                +
                                                                                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                                                specId, comp[0], comp[1], comp[2], comp[3], comp[4],
                                                                comp[5], comp[6], comp[7]);
                                        }
                                }
                                log.info(">>>> [SYSTEM INIT] Seeded 5 BOM packaging spec components for KOLMAR-MASTER-001.");

                                // 2-2. product_ingredients 전성분 7종 (배합비율 100%) 등록
                                jdbcTemplate.update("DELETE FROM product_ingredients WHERE product_id = ?",
                                                kolmarProdId);
                                Object[][] kolmarIngredients = new Object[][] {
                                                { "정제수", "Water", "70.0%", "WATER", null, "용제" },
                                                { "프로판다이올", "Propanediol", "10.0%", "PROPANEDIOL", null, "보습제" },
                                                { "병풀추출물", "Centella Asiatica Extract", "7.0%",
                                                                "CENTELLA ASIATICA EXTRACT", null, "피부진정" },
                                                { "나이아신아마이드", "Niacinamide", "5.0%", "NIACINAMIDE", null, "미백기능성" },
                                                { "판테놀", "Panthenol", "5.0%", "PANTHENOL", null, "보습장벽강화" },
                                                { "1,2-헥산다이올", "1,2-Hexanediol", "2.0%", "1,2-HEXANEDIOL", null,
                                                                "보존제" },
                                                { "소듐하이알루로네이트", "Sodium Hyaluronate", "1.0%", "SODIUM HYALURONATE",
                                                                null, "보습제" }
                                };

                                for (Object[] ing : kolmarIngredients) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO product_ingredients (product_id, kor_name, eng_name, content_percent, inci_name, allergen_mark, limit_class) "
                                                                        +
                                                                        "VALUES (?, ?, ?, ?, ?, ?, ?)",
                                                        kolmarProdId, ing[0], ing[1], ing[2], ing[3], ing[4], ing[5]);
                                }

                                jdbcTemplate.update(
                                                "UPDATE products SET ingredients = '정제수(70.0%), 프로판다이올(10.0%), 병풀추출물(7.0%), 나이아신아마이드(5.0%), 판테놀(5.0%), 1,2-헥산다이올(2.0%), 소듐하이알루로네이트(1.0%)' WHERE id = ?",
                                                kolmarProdId);
                                log.info(">>>> [SYSTEM INIT] Seeded 7 ingredients for KOLMAR-MASTER-001.");
                        }

                        // =========================================================================
                        // 3. 기획세트 품목 상세정보 시딩 및 구성품 완성
                        // =========================================================================

                        // 3-1. 기획세트 1: SET-CENTELLA-SPECIAL-01 ([기획세트] 센텔라 수분크림 1+1 기획세트_GENERAL)
                        Integer set1Count = jdbcTemplate.queryForObject(
                                        "SELECT COUNT(*) FROM products WHERE item_code = 'SET-CENTELLA-SPECIAL-01'",
                                        Integer.class);
                        if (set1Count == null || set1Count == 0) {
                                jdbcTemplate.update(
                                                "INSERT INTO products (item_code, product_name, english_product_name, brand_id, manufacturer_id, "
                                                                +
                                                                "product_type, is_planning_set, is_parent, is_master, status, active, is_deleted, created_at, updated_at, version, "
                                                                +
                                                                "capacity, weight, width, length, height, width_inch, length_inch, height_inch, "
                                                                +
                                                                "material_body, material_outer_box, material_remarks, manufacturer_container, manufacturer_outer_box, "
                                                                +
                                                                "recycle_grade, recycle_eval_no, recycle_material, has_inbox, "
                                                                +
                                                                "inbox_quantity, inbox_width, inbox_length, inbox_height, inbox_weight, "
                                                                +
                                                                "outbox_quantity, outbox_width, outbox_length, outbox_height, outbox_weight, "
                                                                +
                                                                "pallet_quantity, pallet_width, pallet_length, pallet_height, opened_shelf_life_months, shelf_life_months, photo_audit_disclosed) "
                                                                +
                                                                "VALUES (?, ?, ?, ?, ?, '기획세트', true, true, false, '양산', true, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 1, "
                                                                +
                                                                "'100ml+100ml', '320g', 105.0, 52.0, 145.0, 4.13, 2.05, 5.71, "
                                                                +
                                                                "'PET-G/PP', 'CCP 종이(350g/m²)', '센텔라 수분크림 2개입 1+1 스페셜 기획세트 패키지', '연우', '태양당인쇄', "
                                                                +
                                                                "'우수', '2026-RE-301', 'PET-G/PP/종이', true, " +
                                                                "5, 230, 280, 155, 1.8, " +
                                                                "20, 480, 300, 330, 7.2, " +
                                                                "600, 1100, 1100, 1200, 12, 36, true)",
                                                "SET-CENTELLA-SPECIAL-01", "[기획세트] 센텔라 수분크림 1+1 기획세트_GENERAL",
                                                "Centella Cream 1+1 Special Set",
                                                brandId, mfrId);
                        }

                        Long set1Id = jdbcTemplate
                                        .query("SELECT id FROM products WHERE item_code = 'SET-CENTELLA-SPECIAL-01' LIMIT 1",
                                                        (rs, rowNum) -> rs.getLong(1))
                                        .stream().findFirst().orElse(null);
                        if (set1Id != null) {
                                // 구성품 테이블 (product_components) 동기화: PARENT-001 수량 2개
                                jdbcTemplate.update("DELETE FROM product_components WHERE product_id = ?", set1Id);
                                jdbcTemplate.update(
                                                "INSERT INTO product_components (product_id, item_code, product_name, quantity, capacity, weight) "
                                                                +
                                                                "VALUES (?, 'PARENT-001', '[기준 마스터] 프리미엄 센텔라 수분 크림_JP-OFF', 2, '100ml', '120g')",
                                                set1Id);
                                // 채널 매핑 (일반)
                                Long genChanId = jdbcTemplate.query(
                                                "SELECT id FROM sales_channels WHERE name = '일반(GENERAL)' LIMIT 1",
                                                (rs, rowNum) -> rs.getLong(1)).stream().findFirst().orElse(null);
                                if (genChanId != null) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO product_sales_channels (product_id, channel_id) " +
                                                                        "SELECT ?, ? WHERE NOT EXISTS (SELECT 1 FROM product_sales_channels WHERE product_id = ? AND channel_id = ?)",
                                                        set1Id, genChanId, set1Id, genChanId);
                                }
                                log.info(">>>> [SYSTEM INIT] Seeded/Aligned SET-CENTELLA-SPECIAL-01 with 2 components.");
                        }

                        // 3-2. 기획세트 2: SET-KOLMAR-DUO-01 ([기획세트] 프리미엄 스킨케어 2종 듀오 세트_GENERAL)
                        Integer set2Count = jdbcTemplate.queryForObject(
                                        "SELECT COUNT(*) FROM products WHERE item_code = 'SET-KOLMAR-DUO-01'",
                                        Integer.class);
                        if (set2Count == null || set2Count == 0) {
                                jdbcTemplate.update(
                                                "INSERT INTO products (item_code, product_name, english_product_name, brand_id, manufacturer_id, "
                                                                +
                                                                "product_type, is_planning_set, is_parent, is_master, status, active, is_deleted, created_at, updated_at, version, "
                                                                +
                                                                "capacity, weight, width, length, height, width_inch, length_inch, height_inch, "
                                                                +
                                                                "material_body, material_outer_box, material_remarks, manufacturer_container, manufacturer_outer_box, "
                                                                +
                                                                "recycle_grade, recycle_eval_no, recycle_material, has_inbox, "
                                                                +
                                                                "inbox_quantity, inbox_width, inbox_length, inbox_height, inbox_weight, "
                                                                +
                                                                "outbox_quantity, outbox_width, outbox_length, outbox_height, outbox_weight, "
                                                                +
                                                                "pallet_quantity, pallet_width, pallet_length, pallet_height, opened_shelf_life_months, shelf_life_months, photo_audit_disclosed) "
                                                                +
                                                                "VALUES (?, ?, ?, ?, ?, '기획세트', true, true, false, '양산', true, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 1, "
                                                                +
                                                                "'100ml+50ml', '295g', 130.0, 55.0, 150.0, 5.12, 2.17, 5.91, "
                                                                +
                                                                "'PET-G/초자유리', 'CCP 종이(350g/m²)', '수분크림 본품 + 한국콜마 에센스 결합 2종 듀오 기획세트', '연우/삼화', '두원팩', "
                                                                +
                                                                "'우수', '2026-RE-302', 'PET-G/초자/종이', true, " +
                                                                "5, 250, 300, 160, 1.7, " +
                                                                "20, 520, 320, 340, 6.8, " +
                                                                "600, 1100, 1100, 1200, 12, 36, true)",
                                                "SET-KOLMAR-DUO-01", "[기획세트] 프리미엄 스킨케어 2종 듀오 세트_GENERAL",
                                                "Premium Skincare 2-Piece Duo Set",
                                                brandId, mfrId);
                        }

                        Long set2Id = jdbcTemplate
                                        .query("SELECT id FROM products WHERE item_code = 'SET-KOLMAR-DUO-01' LIMIT 1",
                                                        (rs, rowNum) -> rs.getLong(1))
                                        .stream().findFirst().orElse(null);
                        if (set2Id != null) {
                                // 구성품 테이블 (product_components) 동기화: PARENT-001(1개) + KOLMAR-MASTER-001(1개)
                                jdbcTemplate.update("DELETE FROM product_components WHERE product_id = ?", set2Id);
                                jdbcTemplate.update(
                                                "INSERT INTO product_components (product_id, item_code, product_name, quantity, capacity, weight) "
                                                                +
                                                                "VALUES (?, 'PARENT-001', '[기준 마스터] 프리미엄 센텔라 수분 크림_JP-OFF', 1, '100ml', '120g')",
                                                set2Id);
                                jdbcTemplate.update(
                                                "INSERT INTO product_components (product_id, item_code, product_name, quantity, capacity, weight) "
                                                                +
                                                                "VALUES (?, 'KOLMAR-MASTER-001', '[마스터] 한국콜마 에센스_JP-OFF', 1, '50ml', '95g')",
                                                set2Id);
                                // 채널 매핑
                                Long genChanId = jdbcTemplate.query(
                                                "SELECT id FROM sales_channels WHERE name = '일반(GENERAL)' LIMIT 1",
                                                (rs, rowNum) -> rs.getLong(1)).stream().findFirst().orElse(null);
                                if (genChanId != null) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO product_sales_channels (product_id, channel_id) " +
                                                                        "SELECT ?, ? WHERE NOT EXISTS (SELECT 1 FROM product_sales_channels WHERE product_id = ? AND channel_id = ?)",
                                                        set2Id, genChanId, set2Id, genChanId);
                                }
                                log.info(">>>> [SYSTEM INIT] Seeded/Aligned SET-KOLMAR-DUO-01 with 2 components.");
                        }

                        // 3-3. 기존에 등록된 모든 기획세트(is_planning_set = true 또는 product_type = '기획세트')의 상세정보
                        // 보정
                        jdbcTemplate.update(
                                        "UPDATE products SET " +
                                                        "product_type = '기획세트', is_planning_set = true, is_parent = true, "
                                                        +
                                                        "capacity = COALESCE(capacity, '100ml+50ml'), " +
                                                        "weight = COALESCE(weight, '295g'), " +
                                                        "width = COALESCE(width, 130.0), length = COALESCE(length, 55.0), height = COALESCE(height, 150.0), "
                                                        +
                                                        "width_inch = COALESCE(width_inch, 5.12), length_inch = COALESCE(length_inch, 2.17), height_inch = COALESCE(height_inch, 5.91), "
                                                        +
                                                        "material_body = COALESCE(material_body, 'PET-G/초자유리'), " +
                                                        "material_outer_box = COALESCE(material_outer_box, 'CCP 종이(350g/m²)'), "
                                                        +
                                                        "recycle_grade = COALESCE(recycle_grade, '우수'), " +
                                                        "recycle_eval_no = COALESCE(recycle_eval_no, '2026-RE-300'), " +
                                                        "recycle_material = COALESCE(recycle_material, 'PET/유리/종이'), " +
                                                        "has_inbox = true, " +
                                                        "inbox_quantity = COALESCE(inbox_quantity, 5), " +
                                                        "inbox_width = COALESCE(inbox_width, 250), inbox_length = COALESCE(inbox_length, 300), inbox_height = COALESCE(inbox_height, 160), inbox_weight = COALESCE(inbox_weight, 1.7), "
                                                        +
                                                        "outbox_quantity = COALESCE(outbox_quantity, 20), " +
                                                        "outbox_width = COALESCE(outbox_width, 520), outbox_length = COALESCE(outbox_length, 320), outbox_height = COALESCE(outbox_height, 340), outbox_weight = COALESCE(outbox_weight, 6.8), "
                                                        +
                                                        "pallet_quantity = COALESCE(pallet_quantity, 600), " +
                                                        "pallet_width = COALESCE(pallet_width, 1100), pallet_length = COALESCE(pallet_length, 1100), pallet_height = COALESCE(pallet_height, 1200) "
                                                        +
                                                        "WHERE (is_planning_set = true OR product_type = '기획세트') AND (is_deleted = false OR is_deleted IS NULL)");

                        // 구성품이 없는 기획세트에 기본 구성품 매핑
                        var planSetIds = jdbcTemplate.queryForList(
                                        "SELECT id FROM products WHERE (is_planning_set = true OR product_type = '기획세트') AND (is_deleted = false OR is_deleted IS NULL) "
                                                        +
                                                        "AND NOT EXISTS (SELECT 1 FROM product_components pc WHERE pc.product_id = products.id)",
                                        Long.class);

                        for (Long psId : planSetIds) {
                                jdbcTemplate.update(
                                                "INSERT INTO product_components (product_id, item_code, product_name, quantity, capacity, weight) "
                                                                +
                                                                "VALUES (?, 'PARENT-001', '[기준 마스터] 프리미엄 센텔라 수분 크림_JP-OFF', 1, '100ml', '120g')",
                                                psId);
                                jdbcTemplate.update(
                                                "INSERT INTO product_components (product_id, item_code, product_name, quantity, capacity, weight) "
                                                                +
                                                                "VALUES (?, 'KOLMAR-MASTER-001', '[마스터] 한국콜마 에센스_JP-OFF', 1, '50ml', '95g')",
                                                psId);
                        }
                        log.info(">>>> [SYSTEM INIT] Completed auto-filling BOM and planning set details for all products.");

                } catch (Exception e) {
                        log.error(">>>> [SYSTEM INIT] [ERROR] Failed to seed master BOM and planning sets: {}",
                                        e.getMessage(), e);
                }
        }

        private void seedAndRepairAnnouncementCategories() {
                log.info(">>>> [SYSTEM INIT] Seeding & Repairing Announcement Categories...");
                try {
                        String[][] defaultCats = {
                                        { "긴급", "#dc2626", "TRUE", "1" },
                                        { "중요", "#ea580c", "TRUE", "2" },
                                        { "법령", "#2563eb", "FALSE", "3" },
                                        { "일반", "#475569", "FALSE", "4" }
                        };
                        for (String[] cat : defaultCats) {
                                String name = cat[0];
                                String color = cat[1];
                                boolean bold = Boolean.parseBoolean(cat[2]);
                                int sortOrder = Integer.parseInt(cat[3]);

                                Integer exists = jdbcTemplate.queryForObject(
                                                "SELECT COUNT(*) FROM announcement_categories WHERE name = ? AND (is_deleted = false OR is_deleted IS NULL)",
                                                Integer.class, name);
                                if (exists == null || exists == 0) {
                                        Integer countBySort = jdbcTemplate.queryForObject(
                                                        "SELECT COUNT(*) FROM announcement_categories WHERE sort_order = ? AND (is_deleted = false OR is_deleted IS NULL)",
                                                        Integer.class, sortOrder);
                                        if (countBySort != null && countBySort > 0) {
                                                jdbcTemplate.update(
                                                                "UPDATE announcement_categories SET name = ?, color = ?, is_bold = ?, is_deleted = false, updated_at = CURRENT_TIMESTAMP WHERE sort_order = ?",
                                                                name, color, bold, sortOrder);
                                        } else {
                                                jdbcTemplate.update(
                                                                "INSERT INTO announcement_categories (name, color, is_bold, sort_order, is_deleted, created_at, updated_at) VALUES (?, ?, ?, ?, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                                                                name, color, bold, sortOrder);
                                        }
                                }
                        }
                        log.info(">>>> [SYSTEM INIT] Announcement categories seeded/repaired successfully.");
                } catch (Exception e) {
                        log.error(">>>> [SYSTEM INIT] Announcement categories repair failed: {}", e.getMessage(), e);
                }
        }

        private void seedAndRepairManufacturerCategories() {
                log.info(">>>> [SYSTEM INIT] Seeding & Repairing Manufacturer Categories...");
                try {
                        String[] defaultMfrCats = { "화장품", "공산품", "부자재(용기)", "사료", "동물용 의약외품" };
                        for (String catName : defaultMfrCats) {
                                Integer exists = jdbcTemplate.queryForObject(
                                                "SELECT COUNT(*) FROM manufacturer_categories WHERE name = ?",
                                                Integer.class, catName);
                                if (exists == null || exists == 0) {
                                        jdbcTemplate.update(
                                                        "INSERT INTO manufacturer_categories (name, is_active, created_at) VALUES (?, TRUE, CURRENT_TIMESTAMP)",
                                                        catName);
                                }
                        }
                        log.info(">>>> [SYSTEM INIT] Manufacturer categories seeded/repaired successfully.");
                } catch (Exception e) {
                        log.error(">>>> [SYSTEM INIT] Manufacturer categories repair failed: {}", e.getMessage(), e);
                }
        }

        private void seedAndRepairManufacturers() {
                try {
                        jdbcTemplate.update(
                                        "UPDATE manufacturers SET name = '글로벌 코스메틱', category = '화장품' WHERE id = 1 AND (name LIKE '%?%' OR name LIKE '%\ufffd%')");
                        jdbcTemplate.update(
                                        "UPDATE manufacturers SET name = '퓨어 코스', category = '화장품' WHERE id = 2 AND (name LIKE '%?%' OR name LIKE '%\ufffd%')");
                        jdbcTemplate.update(
                                        "UPDATE manufacturers SET name = '에코 팜스', category = '동물용 의약외품' WHERE id = 3 AND (name LIKE '%?%' OR name LIKE '%\ufffd%')");
                        jdbcTemplate.update(
                                        "UPDATE manufacturers SET name = '한국콜마', category = '화장품' WHERE (id = 4 OR manufacturer_code = 'M001') AND (name LIKE '%?%' OR name LIKE '%\ufffd%')");
                } catch (Exception ignored) {
                }
        }

        private void seedAndRepairManufacturerDepartments() {
                log.info(">>>> [SYSTEM INIT] Seeding & Repairing Departments, Approval Doc Types, and Rules...");
                try {
                        // Check if departments table exists (case-insensitive for H2/PostgreSQL
                        // compatibility)
                        Integer tableExists = jdbcTemplate.queryForObject(
                                        "SELECT COUNT(*) FROM information_schema.tables WHERE LOWER(table_name) = 'departments'",
                                        Integer.class);
                        if (tableExists != null && tableExists > 0) {
                                java.util.Set<String> targetCompanies = new java.util.LinkedHashSet<>();
                                targetCompanies.add("더파운더즈");

                                try {
                                        java.util.List<String> mfrNames = jdbcTemplate.queryForList(
                                                        "SELECT DISTINCT name FROM manufacturers WHERE name IS NOT NULL AND TRIM(name) != ''",
                                                        String.class);
                                        targetCompanies.addAll(mfrNames);
                                } catch (Exception ex) {
                                        log.debug("No manufacturers table or empty");
                                }

                                String[][] defaultDepts = {
                                                { "SALES", "영업팀", "1" },
                                                { "PROD_MGMT", "생산관리팀", "2" },
                                                { "QC", "품질관리(QC)팀", "3" },
                                                { "PURCHASE", "구매/SCM팀", "4" },
                                                { "RND", "연구개발(R&D)팀", "5" },
                                                { "MGMT", "경영지원팀", "6" },
                                                { "ADMIN_MGMT", "관리팀", "7" },
                                                { "QA", "QA팀", "8" },
                                                { "QUALITY", "품질팀", "9" }
                                };

                                for (String company : targetCompanies) {
                                        for (String[] dept : defaultDepts) {
                                                Integer count = jdbcTemplate.queryForObject(
                                                                "SELECT COUNT(*) FROM departments WHERE company_name = ? AND code = ?",
                                                                Integer.class, company, dept[0]);
                                                if (count == null || count == 0) {
                                                        jdbcTemplate.update(
                                                                        "INSERT INTO departments (company_name, code, name, display_order, is_active, created_at) "
                                                                                        +
                                                                                        "VALUES (?, ?, ?, ?, TRUE, CURRENT_TIMESTAMP)",
                                                                        company, dept[0], dept[1],
                                                                        Integer.parseInt(dept[2]));
                                                }
                                        }
                                }
                                log.info(">>>> [SYSTEM INIT] Departments seeded/repaired successfully for {} companies.",
                                                targetCompanies.size());

                                // Seed default department roles (DEPT_HEAD) for 더파운더즈
                                try {
                                        Integer adminUserId = jdbcTemplate.queryForObject(
                                                        "SELECT MIN(id) FROM users WHERE role LIKE '%ADMIN%' OR id = 1",
                                                        Integer.class);
                                        if (adminUserId == null)
                                                adminUserId = 1;

                                        java.util.List<java.util.Map<String, Object>> founderDepts = jdbcTemplate
                                                        .queryForList(
                                                                        "SELECT id, code, name FROM departments WHERE company_name = '더파운더즈'");
                                        for (java.util.Map<String, Object> dept : founderDepts) {
                                                Long dId = ((Number) dept.get("id")).longValue();
                                                String dCode = (String) dept.get("code");
                                                Integer count = jdbcTemplate.queryForObject(
                                                                "SELECT COUNT(*) FROM department_roles WHERE department_id = ? AND role_code = 'DEPT_HEAD' AND is_active = TRUE",
                                                                Integer.class, dId);
                                                if (count == null || count == 0) {
                                                        Integer targetUserId = adminUserId;
                                                        if ("QC".equalsIgnoreCase(dCode)
                                                                        || "QUALITY".equalsIgnoreCase(dCode)) {
                                                                try {
                                                                        Integer qcId = jdbcTemplate.queryForObject(
                                                                                        "SELECT MIN(id) FROM users WHERE username = 'qc' OR role LIKE '%QUALITY%'",
                                                                                        Integer.class);
                                                                        if (qcId != null)
                                                                                targetUserId = qcId;
                                                                } catch (Exception ignored) {
                                                                }
                                                        } else if ("QA".equalsIgnoreCase(dCode)) {
                                                                try {
                                                                        Integer qaId = jdbcTemplate.queryForObject(
                                                                                        "SELECT MIN(id) FROM users WHERE username = 'qa'",
                                                                                        Integer.class);
                                                                        if (qaId != null)
                                                                                targetUserId = qaId;
                                                                } catch (Exception ignored) {
                                                                }
                                                        }
                                                        jdbcTemplate.update(
                                                                        "INSERT INTO department_roles (department_id, user_id, role_code, is_active, started_at, created_at) VALUES (?, ?, 'DEPT_HEAD', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)",
                                                                        dId, targetUserId);
                                                }
                                        }
                                        log.info(">>>> [SYSTEM INIT] Department roles (DEPT_HEAD) seeded/verified successfully.");
                                } catch (Exception ex) {
                                        log.warn(">>>> [SYSTEM INIT] Failed to seed department roles: {}",
                                                        ex.getMessage());
                                }
                        }

                        // Ensure source_record_id and template_id are nullable on approval_documents
                        try {
                                jdbcTemplate.execute(
                                                "ALTER TABLE approval_documents ALTER COLUMN source_record_id DROP NOT NULL");
                        } catch (Exception ignored) {
                        }
                        try {
                                jdbcTemplate.execute(
                                                "ALTER TABLE approval_documents ALTER COLUMN template_id DROP NOT NULL");
                        } catch (Exception ignored) {
                        }

                        // Seed default approval doc types if empty
                        Integer docTypesTableExists = jdbcTemplate.queryForObject(
                                        "SELECT COUNT(*) FROM information_schema.tables WHERE LOWER(table_name) = 'approval_doc_types'",
                                        Integer.class);
                        if (docTypesTableExists != null && docTypesTableExists > 0) {
                                // Ensure standard approval document types are active
                                try {
                                        jdbcTemplate.update(
                                                        "UPDATE approval_doc_types SET is_active = TRUE WHERE code IN ('CLAIM_REPORT', 'MARKET_RELEASE', 'PROD_AUDIT', 'MFR_AUDIT', 'GENERAL') AND is_active = FALSE");
                                } catch (Exception ignored) {
                                }

                                String[][] defaultDocTypes = {
                                                { "CLAIM_REPORT", "클레임 대책보고서", "claims" },
                                                { "MARKET_RELEASE", "출하 승인서", "market_release_records" },
                                                { "PROD_AUDIT", "공정 품질 감사 보고서", "production_audits" },
                                                { "MFR_AUDIT", "제조사 Audit 보고서", "manufacturer_audits" },
                                                { "GENERAL", "일반 결재 기안서", "approval_documents" }
                                };
                                for (String[] dt : defaultDocTypes) {
                                        Integer count = jdbcTemplate.queryForObject(
                                                        "SELECT COUNT(*) FROM approval_doc_types WHERE code = ?",
                                                        Integer.class, dt[0]);
                                        if (count == null || count == 0) {
                                                jdbcTemplate.update(
                                                                "INSERT INTO approval_doc_types (code, name, source_table, is_active, created_at) VALUES (?, ?, ?, TRUE, CURRENT_TIMESTAMP)",
                                                                dt[0], dt[1], dt[2]);
                                        }
                                }
                                log.info(">>>> [SYSTEM INIT] Default approval document types verified/seeded.");

                                // Seed default approval templates & steps for each doc type
                                Integer adminUserId = jdbcTemplate
                                                .queryForObject("SELECT MIN(id) FROM users WHERE role LIKE '%ADMIN%' OR id = 1",
                                                                Integer.class);
                                if (adminUserId == null)
                                        adminUserId = 1;

                                java.util.List<java.util.Map<String, Object>> allDocTypes = jdbcTemplate
                                                .queryForList("SELECT id, code FROM approval_doc_types");
                                for (java.util.Map<String, Object> dtRow : allDocTypes) {
                                        Long dtId = ((Number) dtRow.get("id")).longValue();
                                        Integer tplCount = jdbcTemplate.queryForObject(
                                                        "SELECT COUNT(*) FROM approval_templates WHERE doc_type_id = ? AND is_current = TRUE",
                                                        Integer.class, dtId);
                                        if (tplCount == null || tplCount == 0) {
                                                jdbcTemplate.update(
                                                                "INSERT INTO approval_templates (doc_type_id, version, is_current, created_by, created_at) VALUES (?, 1, TRUE, ?, CURRENT_TIMESTAMP)",
                                                                dtId, adminUserId);
                                                Long tplId = jdbcTemplate.queryForObject(
                                                                "SELECT id FROM approval_templates WHERE doc_type_id = ? AND is_current = TRUE ORDER BY id DESC LIMIT 1",
                                                                Long.class, dtId);
                                                if (tplId != null) {
                                                        jdbcTemplate.update(
                                                                        "INSERT INTO approval_template_steps (template_id, step_order, step_type, assignee_type, assignee_role, is_required) VALUES (?, 1, 'APPROVAL', 'ROLE', 'DEPT_HEAD', TRUE)",
                                                                        tplId);
                                                }
                                        }
                                }
                                log.info(">>>> [SYSTEM INIT] Default approval templates & steps verified/seeded.");
                        }

                        // Seed default approval notification rules if empty
                        Integer rulesTableExists = jdbcTemplate.queryForObject(
                                        "SELECT COUNT(*) FROM information_schema.tables WHERE LOWER(table_name) = 'notification_rules'",
                                        Integer.class);
                        if (rulesTableExists != null && rulesTableExists > 0) {
                                String[][] defaultRules = {
                                                { "MY_TURN", "IN_APP" },
                                                { "MY_TURN", "EMAIL" },
                                                { "REFERENCE_TAGGED", "IN_APP" },
                                                { "REFERENCE_TAGGED", "EMAIL" },
                                                { "REJECTED", "IN_APP" },
                                                { "REJECTED", "EMAIL" },
                                                { "APPROVED", "IN_APP" },
                                                { "APPROVED", "EMAIL" },
                                                { "RECALLED", "IN_APP" },
                                                { "RECALLED", "EMAIL" }
                                };
                                for (String[] rule : defaultRules) {
                                        Integer count = jdbcTemplate.queryForObject(
                                                        "SELECT COUNT(*) FROM notification_rules WHERE event_type = ? AND channel = ?",
                                                        Integer.class, rule[0], rule[1]);
                                        if (count == null || count == 0) {
                                                jdbcTemplate.update(
                                                                "INSERT INTO notification_rules (event_type, channel, is_active) VALUES (?, ?, TRUE)",
                                                                rule[0], rule[1]);
                                        }
                                }
                                log.info(">>>> [SYSTEM INIT] Default notification rules verified/seeded.");
                        }
                } catch (Exception e) {
                        log.error(">>>> [SYSTEM INIT] Departments and approval master seeding failed: {}",
                                        e.getMessage(), e);
                }
        }

        private void seedAndRepairDynamicScreens() {
                try {
                        Integer tableExists = jdbcTemplate.queryForObject(
                                        "SELECT COUNT(*) FROM information_schema.tables WHERE LOWER(table_name) = 'dynamic_screen'",
                                        Integer.class);
                        if (tableExists != null && tableExists > 0) {
                                org.springframework.core.io.Resource res119 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V119__dynamic_screen_indexes_and_seeds.sql");
                                org.springframework.core.io.Resource res120 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V120__seed_dynamic_claim_screen_columns.sql");
                                org.springframework.core.io.Resource res121 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V121__seed_system_standard_menus.sql");
                                org.springframework.core.io.Resource res122 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V122__seed_all_system_standard_submenus.sql");
                                org.springframework.core.io.Resource res123 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V123__seed_menu_dividers.sql");
                                org.springframework.core.io.Resource res124 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V124__update_product_search_filter_catalog_label.sql");
                                org.springframework.core.io.Resource res125 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V125__sync_dynamic_screen_product_endpoint.sql");
                                org.springframework.core.io.Resource res126 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V126__seed_product_bom_inquiry_submenu.sql");
                                org.springframework.core.io.Resource res127 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V127__reposition_and_rename_menu_management.sql");
                                org.springframework.core.io.Resource res128 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V128__rename_menu_management_to_screen_and_menu.sql");
                                org.springframework.core.io.Resource res133 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V133__create_medical_device_products_and_manual_menus.sql");
                                org.springframework.core.io.Resource res134 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V134__create_controlled_documents_and_dms_menus.sql");
                                org.springframework.core.io.Resource res135 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V135__create_training_and_competence_management.sql");
                                org.springframework.core.io.Resource res136 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V136__create_risk_management_iso14971.sql");
                                org.springframework.core.io.Resource res137 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V137__create_design_controls_dhf.sql");
                                org.springframework.core.io.Resource res138 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V138__create_change_control_management.sql");
                                org.springframework.core.io.Resource res139 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V139__create_supplier_management.sql");
                                org.springframework.core.io.Resource res140 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V140__create_traceability_and_external_integration.sql");
                                org.springframework.core.io.Resource res141 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V141__create_non_conformance_and_release_controls.sql");
                                org.springframework.core.io.Resource res142 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V142__create_complaint_and_adverse_event_management.sql");
                                org.springframework.core.io.Resource res143 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V143__create_capa_management.sql");
                                org.springframework.core.io.Resource res144 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V144__create_vigilance_and_recall_management.sql");
                                org.springframework.core.io.Resource res157 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V157__add_coa_history_menu_and_permissions.sql");
                                org.springframework.core.io.Resource res158 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V158__reorder_dynamic_menus.sql");
                                org.springframework.core.io.Resource res159 = new org.springframework.core.io.ClassPathResource(
                                                "db/migration/V159__add_bug_report_feedback_columns.sql");
                                org.springframework.jdbc.datasource.init.ResourceDatabasePopulator populator = new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                                                res119, res120, res121, res122, res123, res124, res125, res126, res127,
                                                res128, res133, res134,
                                                res135, res136, res137, res138, res139, res140, res141, res142, res143,
                                                res144, res157, res158, res159);
                                populator.setSqlScriptEncoding("UTF-8");
                                populator.setContinueOnError(true);
                                populator.execute(jdbcTemplate.getDataSource());
                                log.info(
                                                ">>>> [SYSTEM INIT] Dynamic screens, columns, menus, and dividers seeded/verified successfully.");
                        }
                } catch (Exception e) {
                        log.error(">>>> [SYSTEM INIT] Failed to seed dynamic screens: {}", e.getMessage(), e);
                }
        }

        /**
         * 핵심 동적 화면(SCR_NOTION_PRODUCT, SCR_DYNAMIC_CLAIM) 및 검색/컬럼 메타데이터를 멱등적으로 보정합니다.
         * 운영 DB에 이미 존재하는 화면 설정은 덮어쓰지 않고 누락된 경우에만 기본 시드를 적재합니다.
         */
        private void ensureCoreDynamicScreensExist() {
                MasterDataSource productSource = ensureMasterDataSource("PRODUCT", "products", "id", "product_name",
                                "/api/products/search", "제품 마스터");
                MasterDataSource manufacturerSource = ensureMasterDataSource("MANUFACTURER", "manufacturers", "id",
                                "name", "/api/manufacturers/search", "제조사 마스터");

                SearchFieldCatalog textSearch = ensureSearchCatalog("TEXT_SEARCH", "통합 키워드", "TEXT", "TextInput", null);
                SearchFieldCatalog manufacturerSearch = ensureSearchCatalog("MANUFACTURER_NAME", "제조사", "RELATION",
                                "RelationSearch", manufacturerSource);
                SearchFieldCatalog dateRangeSearch = ensureSearchCatalog("DATE_RANGE", "기간 검색", "DATE_RANGE",
                                "DateRangePicker", null);
                SearchFieldCatalog statusSearch = ensureSearchCatalog("STATUS", "진행 상태", "SELECT", "SelectBox", null);
                ensureSearchCatalog("PRODUCT_NAME", "제품명", "RELATION", "RelationSearch", productSource);

                DynamicScreen notionProduct = dynamicScreenRepository.findByScreenCode("SCR_NOTION_PRODUCT")
                                .orElseGet(() -> dynamicScreenRepository.save(DynamicScreen.builder()
                                                .screenCode("SCR_NOTION_PRODUCT")
                                                .screenName("제품 메타 다이나믹 뷰 (Notion형)")
                                                .screenType("GRID")
                                                .apiEndpoint("/api/products")
                                                .targetTable("products")
                                                .description("Notion 속성형 제품 동적 그리드 및 사용자 커스텀 컬럼 뷰")
                                                .enableRowSelection(true)
                                                .rowSelectionMode("MULTI")
                                                .isActive(true)
                                                .build()));

                if (screenSearchFieldRepository.findByScreenIdOrderByDisplayOrderAsc(notionProduct.getId()).isEmpty()) {
                        screenSearchFieldRepository.save(ScreenSearchField.builder().screen(notionProduct)
                                        .catalog(textSearch).displayOrder(1).build());
                        screenSearchFieldRepository.save(ScreenSearchField.builder().screen(notionProduct)
                                        .catalog(manufacturerSearch).displayOrder(2).build());
                }
                if (screenGridColumnRepository.findByScreenIdOrderByDisplayOrderAsc(notionProduct.getId()).isEmpty()) {
                        screenGridColumnRepository.save(ScreenGridColumn.builder().screen(notionProduct)
                                        .fieldKey("itemCode").label("품목코드").fieldType("TEXT").width(140).sortable(true)
                                        .editable(false).displayOrder(1).isMeasure(false).isDimension(true).build());
                        screenGridColumnRepository.save(ScreenGridColumn.builder().screen(notionProduct)
                                        .fieldKey("productName").label("제품명").fieldType("TEXT").width(220)
                                        .sortable(true).editable(true).displayOrder(2).isMeasure(false)
                                        .isDimension(true).build());
                        screenGridColumnRepository.save(ScreenGridColumn.builder().screen(notionProduct)
                                        .fieldKey("brand").label("브랜드").fieldType("TEXT").width(120).sortable(true)
                                        .editable(true).displayOrder(3).isMeasure(false).isDimension(true).build());
                        screenGridColumnRepository.save(ScreenGridColumn.builder().screen(notionProduct)
                                        .fieldKey("manufacturer").label("제조사").fieldType("RELATION").width(150)
                                        .sortable(true).editable(false).displayOrder(4).isMeasure(false)
                                        .isDimension(true).build());
                }

                DynamicScreen dynamicClaim = dynamicScreenRepository.findByScreenCode("SCR_DYNAMIC_CLAIM")
                                .orElseGet(() -> dynamicScreenRepository.save(DynamicScreen.builder()
                                                .screenCode("SCR_DYNAMIC_CLAIM")
                                                .screenName("클레임 다이나믹 분석 뷰")
                                                .screenType("GRID")
                                                .apiEndpoint("/api/claims")
                                                .targetTable("claims")
                                                .description("규칙 기반 대시보드 자동 연동 클레임 그리드")
                                                .enableRowSelection(true)
                                                .rowSelectionMode("MULTI")
                                                .isActive(true)
                                                .build()));

                if (screenSearchFieldRepository.findByScreenIdOrderByDisplayOrderAsc(dynamicClaim.getId()).isEmpty()) {
                        screenSearchFieldRepository.save(ScreenSearchField.builder().screen(dynamicClaim)
                                        .catalog(textSearch).displayOrder(1).build());
                        screenSearchFieldRepository.save(ScreenSearchField.builder().screen(dynamicClaim)
                                        .catalog(dateRangeSearch).displayOrder(2).build());
                        screenSearchFieldRepository.save(ScreenSearchField.builder().screen(dynamicClaim)
                                        .catalog(statusSearch).displayOrder(3).build());
                }
                if (screenGridColumnRepository.findByScreenIdOrderByDisplayOrderAsc(dynamicClaim.getId()).isEmpty()) {
                        screenGridColumnRepository.save(ScreenGridColumn.builder().screen(dynamicClaim)
                                        .fieldKey("claimNumber").label("클레임 번호").fieldType("TEXT").width(150)
                                        .sortable(true).editable(false).displayOrder(1).isMeasure(false)
                                        .isDimension(true).build());
                        screenGridColumnRepository.save(ScreenGridColumn.builder().screen(dynamicClaim)
                                        .fieldKey("claimType").label("클레임 유형").fieldType("TEXT").width(130)
                                        .sortable(true).editable(true).displayOrder(2).isMeasure(false)
                                        .isDimension(true).build());
                        screenGridColumnRepository.save(ScreenGridColumn.builder().screen(dynamicClaim)
                                        .fieldKey("receiptDate").label("접수일자").fieldType("DATE").width(130)
                                        .sortable(true).editable(true).displayOrder(3).isMeasure(false)
                                        .isDimension(true).build());
                        screenGridColumnRepository.save(ScreenGridColumn.builder().screen(dynamicClaim)
                                        .fieldKey("defectQuantity").label("불량 수량").fieldType("NUMBER").width(120)
                                        .sortable(true).editable(true).displayOrder(4).isMeasure(true)
                                        .isDimension(false).build());
                        screenGridColumnRepository.save(ScreenGridColumn.builder().screen(dynamicClaim)
                                        .fieldKey("claimCost").label("클레임 비용(원)").fieldType("NUMBER").width(140)
                                        .sortable(true).editable(true).displayOrder(5).isMeasure(true)
                                        .isDimension(false).build());
                        screenGridColumnRepository.save(ScreenGridColumn.builder().screen(dynamicClaim)
                                        .fieldKey("status").label("처리 상태").fieldType("SELECT").width(120).sortable(true)
                                        .editable(true).displayOrder(6).isMeasure(false).isDimension(true).build());
                }
        }

        private MasterDataSource ensureMasterDataSource(String sourceKey, String sourceTable, String valueField,
                        String displayField, String endpoint, String description) {
                return masterDataSourceRepository.findBySourceKey(sourceKey)
                                .orElseGet(() -> masterDataSourceRepository.save(MasterDataSource.builder()
                                                .sourceKey(sourceKey)
                                                .sourceTable(sourceTable)
                                                .valueField(valueField)
                                                .displayField(displayField)
                                                .searchApiEndpoint(endpoint)
                                                .description(description)
                                                .build()));
        }

        private SearchFieldCatalog ensureSearchCatalog(String catalogKey, String label, String fieldType,
                        String componentKey, MasterDataSource relationSource) {
                return searchFieldCatalogRepository.findByCatalogKey(catalogKey)
                                .orElseGet(() -> searchFieldCatalogRepository.save(SearchFieldCatalog.builder()
                                                .catalogKey(catalogKey)
                                                .label(label)
                                                .fieldType(fieldType)
                                                .componentKey(componentKey)
                                                .relationSource(relationSource)
                                                .build()));
        }
}
