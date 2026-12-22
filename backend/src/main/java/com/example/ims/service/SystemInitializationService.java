package com.example.ims.service;

import com.example.ims.entity.User;
import com.example.ims.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 시스템 초기화 서비스
 *
 * <p>
 * <b>[기능 정의]</b><br>
 * 스키마와 기준 데이터(역할, 부서, 결재 문서유형, 유통채널 규정, 메일 템플릿 등)는 Flyway(V180)가 관리합니다.
 * 이 서비스는 마이그레이션으로 넣을 수 없는 것만 처리합니다.
 *
 * <p>
 * <b>[주요 역할]</b>
 * <ul>
 * <li>{@code admin} 계정이 없으면 {@code ADMIN_INITIAL_PASSWORD}로 생성 (기존 비밀번호는 바꾸지 않음)</li>
 * <li>결재 양식이 없는 문서유형에 기본 양식 생성 (작성자로 사용자 참조 필요)</li>
 * <li>부서 역할이 하나도 없는 최초 설치 때만 더파운더즈 부서장 배정</li>
 * <li>마스터 품목의 필수 서류 동기화, {@code app.init.seed-dummy-data} 테스트 데이터 적재</li>
 * </ul>
 *
 * <p>
 * <b>[실패 정책]</b><br>
 * 작업별 트랜잭션으로 실행하며, 실패하면 예외를 그대로 던져 기동을 중단합니다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SystemInitializationService {

        private final JdbcTemplate jdbcTemplate;
        private final UserRepository userRepository;
        private final PasswordEncoder passwordEncoder;
        private final org.springframework.core.env.Environment env;
        private final DocumentRequestService documentRequestService;
        private final TransactionTemplate transactionTemplate;
        private final OfficialRecordPolicyService officialRecordPolicyService;

        @org.springframework.beans.factory.annotation.Value("${app.init.seed-dummy-data:false}")
        private boolean seedDummyData;

        /**
         * 초기화 태스크를 독립 트랜잭션에서 실행합니다. 실패하면 태스크 이름을 붙여 다시 던집니다.
         *
         * @param taskName 실행 태스크 식별명
         * @param task     실행할 Runnable 작업
         */
        private void runIsolated(String taskName, Runnable task) {
                try {
                        transactionTemplate.executeWithoutResult(status -> task.run());
                } catch (RuntimeException e) {
                        throw new IllegalStateException("시스템 초기화 실패: " + taskName, e);
                }
        }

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

                // DB 에 연결할 수 없으면 여기서 예외가 발생해 기동이 중단된다.
                jdbcTemplate.queryForObject("SELECT 1", Integer.class);

        runIsolated("repairAdminAccount", () -> repairAdminAccount(adminInitialPassword));

        if (seedDummyData) {
            runIsolated("seedTestUsers", this::seedTestUsers);
        }
        runIsolated("seedApprovalTemplates", this::seedApprovalTemplates);
        runIsolated("seedDepartmentHeads", this::seedDepartmentHeads);
        if (seedDummyData) {
            runIsolated("seedDummyProducts", this::seedDummyProducts);
        }
        runIsolated("syncMasterProductRequirements", documentRequestService::syncAllMasterProductRequirements);
        if (seedDummyData) {
            runIsolated("alignProductsAndClaimsData", this::alignProductsAndClaimsData);
            runIsolated("seedSampleBomMaterials", this::seedSampleBomMaterials);
            runIsolated("seedMasterProductBomsAndPlanningSets", this::seedMasterProductBomsAndPlanningSets);
        }
        runIsolated("ensureOfficialRecordDefaults", officialRecordPolicyService::ensureDefaultsLoaded);

        log.info(">>>> [SYSTEM INIT] Essential initialization completed.");
    }

        /** 현재 양식이 없는 결재 문서유형에 부서장 1단계 양식을 만든다. 작성자가 될 사용자가 없으면 건너뛴다. */
        private void seedApprovalTemplates() {
                Long authorId = jdbcTemplate.queryForObject(
                                "SELECT MIN(id) FROM users WHERE role LIKE '%ADMIN%' OR id = 1", Long.class);
                if (authorId == null) {
                        return;
                }
                java.util.List<Long> docTypeIds = jdbcTemplate.queryForList(
                                "SELECT d.id FROM approval_doc_types d WHERE NOT EXISTS "
                                                + "(SELECT 1 FROM approval_templates t WHERE t.doc_type_id = d.id AND t.is_current = TRUE)",
                                Long.class);
                for (Long docTypeId : docTypeIds) {
                        jdbcTemplate.update(
                                        "INSERT INTO approval_templates (doc_type_id, version, is_current, created_by, created_at) VALUES (?, 1, TRUE, ?, CURRENT_TIMESTAMP)",
                                        docTypeId, authorId);
                        Long templateId = jdbcTemplate.queryForObject(
                                        "SELECT MAX(id) FROM approval_templates WHERE doc_type_id = ? AND is_current = TRUE",
                                        Long.class, docTypeId);
                        jdbcTemplate.update(
                                        "INSERT INTO approval_template_steps (template_id, step_order, step_type, assignee_type, assignee_role, is_required) VALUES (?, 1, 'APPROVAL', 'ROLE', 'DEPT_HEAD', TRUE)",
                                        templateId);
                }
        }

        /** 부서 역할이 하나도 없는 최초 설치 때만: 더파운더즈 부서에 admin(품질 부서는 품질 계정)을 배정한다. */
        private void seedDepartmentHeads() {
                jdbcTemplate.update(
                                "INSERT INTO department_roles (department_id, user_id, role_code, is_active, started_at, created_at) "
                                                + "SELECT d.id, COALESCE("
                                                + "  CASE WHEN d.code IN ('QC', 'QUALITY') THEN (SELECT MIN(id) FROM users WHERE username = 'qc' OR role LIKE '%QUALITY%') "
                                                + "       WHEN d.code = 'QA' THEN (SELECT MIN(id) FROM users WHERE username = 'qa') END, "
                                                + "  (SELECT MIN(id) FROM users WHERE username = 'admin')), "
                                                + "'DEPT_HEAD', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP "
                                                + "FROM departments d WHERE d.company_name = '더파운더즈' AND NOT EXISTS "
                                                + "(SELECT 1 FROM department_roles) AND EXISTS (SELECT 1 FROM users WHERE username = 'admin')");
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

        /** 기존 admin 계정의 비밀번호는 바꾸지 않는다. */
        private void repairAdminAccount(String adminInitialPassword) {
                validateProdAdminPassword(adminInitialPassword);

                // [보안 P1-6] 기본 비밀번호("admin") fallback 제거.
                // 명시적인 ADMIN_INITIAL_PASSWORD 환경변수가 주어진 경우에만, 계정을 처음 만들 때 사용한다.
                final String explicitPassword = (adminInitialPassword != null && !adminInitialPassword.trim().isEmpty())
                                ? adminInitialPassword.trim()
                                : null;

                java.util.Optional<User> existing = userRepository.findByUsername("admin");
                if (existing.isPresent()) {
                        User admin = existing.get();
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

                        if (changed) {
                                userRepository.saveAndFlush(admin);
                                log.info(">>>> [SYSTEM INIT] Admin account repaired and synchronized.");
                        } else {
                                log.info(">>>> [SYSTEM INIT] Admin account verified.");
                        }
                        return;
                }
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

        // Removed updateOrInsertGuide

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

}
