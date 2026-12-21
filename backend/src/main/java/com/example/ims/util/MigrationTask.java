package com.example.ims.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.example.ims.entity.ProductType;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * [기능 정의] 로컬 개발 환경(`local` 프로파일) 기동 시 스키마 보정 및 초기 마스터 데이터를 자동 시딩하는 마이그레이션 러너.
 * [주요 역할]
 * - 누락된 컬럼/테이블(`ALTER TABLE ... ADD COLUMN IF NOT EXISTS`, `CREATE TABLE IF NOT EXISTS`)을 보정합니다.
 * - BOM 카테고리, 포장 방법 템플릿, 판매 채널 및 채널 포장 규칙, 기본 사용자 계정, Audit 템플릿, 제조사 코드/구분 데이터를 시딩·백필합니다.
 * [트랜잭션/보안/성능 정책]
 * - `@Profile("local")`로 제한되어 운영 환경에서는 실행되지 않습니다.
 * - 각 시딩 단계는 멱등성(건수 확인 또는 `NOT EXISTS`)을 유지하며 예외 시 경고 로그 후 계속 진행합니다.
 * [연관 컴포넌트] {@link JdbcTemplate}, {@link org.springframework.security.crypto.password.PasswordEncoder}, {@link ProductType}
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Profile("local")
public class MigrationTask implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;
    private final org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    /**
     * 애플리케이션 기동 시 스키마 마이그레이션 및 초기 데이터 시딩 작업을 순차 실행합니다.
     *
     * @param args 커맨드라인 인자
     */
    @Override
    public void run(String... args) {
        // [P2-1] 기동 시 런타임 ALTER TABLE / CREATE TABLE 및 자동 시딩은 Flyway 마이그레이션(V170)으로 이관됨.
        // 앱 기동 시에는 스키마 변경 및 자동 시딩 SQL을 실행하지 않는다.
        log.info("MigrationTask: runtime DDL and seeding are disabled (managed by Flyway migrations).");
    }

    /** BOM 카테고리 테이블이 비어 있을 경우 기본 대/중분류 데이터를 시딩합니다. */
    private void seedBomCategories() {
        try {
            Integer catCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM bom_categories", Integer.class);
            if (catCount != null && catCount == 0) {
                log.info("Seeding initial BOM Categories...");
                String[][] initialData = {
                    {"용기", "PET병"}, {"용기", "초자(유리)"}, {"용기", "파우치"}, {"용기", "필름"}, {"용기", "합성수지 용기(헤비브로우, 트레이)"}, {"용기", "튜브"}, {"용기", "기타"},
                    {"캡", "원터치캡"}, {"캡", "막캡"}, {"캡", "스포이드"}, {"캡", "펌프"}, {"캡", "기타"},
                    {"라벨", "PP"}, {"라벨", "LDPE"}, {"라벨", "PET"}, {"라벨", "은박 + PP"}, {"라벨", "은박 + LDPE"}, {"라벨", "은박 + PET"}, {"라벨", "복합재질"}, {"라벨", "기타"},
                    {"단상자", "뷰티팩"}, {"단상자", "일반 종이"}, {"단상자", "기타"},
                    {"봉합라벨", "PP"}, {"봉합라벨", "LDPE"}, {"봉합라벨", "PET"}, {"봉합라벨", "기타"},
                    {"기타 잡자재", "실링지"}, {"기타 잡자재", "박킹"}, {"기타 잡자재", "리드"}, {"기타 잡자재", "기타"}
                };
                for (String[] data : initialData) {
                    jdbcTemplate.update("INSERT INTO bom_categories (main_type, sub_type, active, updated_by, updated_at) VALUES (?, ?, true, 'SYSTEM', CURRENT_TIMESTAMP)", data[0], data[1]);
                }
            }
        } catch (Exception e) {
            log.warn("BOM Categories seeding skipped: {}", e.getMessage());
        }
    }

    /** 제품 유형별 포장 방법 템플릿 및 기본 3단계 지침을 시딩합니다. */
    private void seedPackagingTemplates() {
        try {
            Integer templateCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM packaging_method_templates", Integer.class);
            if (templateCount != null && templateCount == 0) {
                log.info("Seeding 9 Product Type Templates...");
                for (ProductType type : ProductType.values()) {
                    jdbcTemplate.update("INSERT INTO packaging_method_templates (product_type, updated_by) VALUES (?, ?)", 
                        type.name(), "SYSTEM");
                    
                    Integer tid = jdbcTemplate.queryForObject("SELECT id FROM packaging_method_templates WHERE product_type = ?", Integer.class, type.name());
                    jdbcTemplate.update("INSERT INTO packaging_method_template_steps (template_id, step_number, instruction) VALUES (?, ?, ?)",
                        tid, 1, "Step 1: 용기/자재 준비 및 세척 상태 확인");
                    jdbcTemplate.update("INSERT INTO packaging_method_template_steps (template_id, step_number, instruction) VALUES (?, ?, ?)",
                        tid, 2, "Step 2: 충진 및 캡핑 (토크 확인 필수)");
                    jdbcTemplate.update("INSERT INTO packaging_method_template_steps (template_id, step_number, instruction) VALUES (?, ?, ?)",
                        tid, 3, "Step 3: 단상자 포장 및 봉합라벨 부착");
                }
            }
        } catch (Exception e) {
            log.warn("Packaging templates seeding failed: {}", e.getMessage());
        }
    }

    /** 판매 채널 테이블이 비어 있을 경우 기본 채널 목록을 시딩합니다. */
    private void seedSalesChannels() {
        try {
            Integer channelCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sales_channels", Integer.class);
            if (channelCount != null && channelCount == 0) {
                log.info("Seeding initial Sales Channels...");
                String[] channels = {"JP/OFF", "JP/ON(AMZ)", "Domestic/OY", "EU/ON(AMZ)", "Export/Others"};
                for (String name : channels) {
                    jdbcTemplate.update("INSERT INTO sales_channels (name, active, updated_by, updated_at) VALUES (?, true, 'SYSTEM', CURRENT_TIMESTAMP)", name);
                }
            }
        } catch (Exception e) {
            log.warn("Sales channels seeding failed: {}", e.getMessage());
        }
    }

    /** 영문 규칙값을 한글화하고 주요 판매 채널별 포장/물류 규칙을 시딩합니다. */
    private void seedInitialRules() {
        // 기존 영문 데이터 한글화 트리거
        updateExistingRulesToKorean();

        // 1. JP/OFF
        seedRule("JP/OFF", "LABELING", "제조번호만 표시", "용기와 단상자에 제조번호만 착인 또는 압인 (사용기한 착인/압인 금지)");
        seedRule("JP/OFF", "LABELING", "사용기한 미표시", "각종 현품표(지퍼백, 인박스, 아웃박스, 팔레트)에 '사용기한 표시 금지'");
        seedRule("JP/OFF", "PROMOTION", "본품→증정품 순서", "기획세트: 단상자에 본품->증정품 순으로 모든 제조번호 착인 (1줄 권장). 현품표에도 동일 순서 표시 필수");
        seedRule("JP/OFF", "PACKAGING", "인박스 필수", "JP/OFF 제품은 반드시 인박스 사양을 사용해야 함");

        // 2. JP/ON(AMZ)
        seedRule("JP/ON(AMZ)", "PACKAGING", "지퍼백 주의문구", "지퍼백 사양 사용 시 현품표 하단에 일본어 주의 문구 기재 필수");

        // 3. Domestic/OY
        seedRule("Domestic/OY", "LOGISTICS", "아주팔레트", "아주팔레트 1,100 x 1,100 mm 사용");
        seedRule("Domestic/OY", "LOGISTICS", "높이 1,050mm", "팔레트 높이 제외 1,050mm 까지만 적재 가능");

        // 4. EU/ON(AMZ)
        seedRule("EU/ON(AMZ)", "LOGISTICS", "훈증 팔레트", "나무 팔레트 1,200 x 800 mm 훈증 팔레트 사용");
        seedRule("EU/ON(AMZ)", "LOGISTICS", "패드/각대 필수", "패드와 각대(Angle) 사용 필수");

        // 5. Export/Others
        seedRule("Export/Others", "LOGISTICS", "수출용 팔레트", "수출용 일회용 팔레트 사용");
        seedRule("Export/Others", "LOGISTICS", "패드/각대 필수", "패드와 각대(Angle) 사용 필수");
    }

    /** 기존 영문 코드 기반의 채널 포장 규칙 값을 한국어 표준 명칭으로 일괄 변환합니다. */
    private void updateExistingRulesToKorean() {
        try {
            log.info("Updating existing rules to Korean values...");
            jdbcTemplate.update("UPDATE channel_packaging_rules SET rule_value = '제조번호만 표시' WHERE rule_value = 'ONLY_LOT'");
            jdbcTemplate.update("UPDATE channel_packaging_rules SET rule_value = '사용기한 미표시' WHERE rule_value = 'NO_EXPIRY'");
            jdbcTemplate.update("UPDATE channel_packaging_rules SET rule_value = '본품→증정품 순서' WHERE rule_value = 'SEQUENCE'");
            jdbcTemplate.update("UPDATE channel_packaging_rules SET rule_value = '인박스 필수' WHERE rule_value = 'INBOX_MANDATORY'");
            jdbcTemplate.update("UPDATE channel_packaging_rules SET rule_value = '지퍼백 주의문구' WHERE rule_value = 'ZIPPER_WARNING'");
            jdbcTemplate.update("UPDATE channel_packaging_rules SET rule_value = '아주팔레트' WHERE rule_value = 'PALLET_SPEC' AND warning_message LIKE '%아주%'");
            jdbcTemplate.update("UPDATE channel_packaging_rules SET rule_value = '훈증 팔레트' WHERE rule_value = 'PALLET_SPEC' AND warning_message LIKE '%훈증%'");
            jdbcTemplate.update("UPDATE channel_packaging_rules SET rule_value = '수출용 팔레트' WHERE rule_value = 'PALLET_SPEC' AND warning_message LIKE '%수출용%'");
            jdbcTemplate.update("UPDATE channel_packaging_rules SET rule_value = '패드/각대 필수' WHERE rule_value = 'PROTECTION'");
            jdbcTemplate.update("UPDATE channel_packaging_rules SET rule_value = '높이 1,050mm' WHERE rule_value = 'LOAD_HEIGHT'");
        } catch (Exception e) {
            log.warn("Rule data localization failed: {}", e.getMessage());
        }
    }

    /**
     * 특정 판매 채널에 포장 규칙이 존재하지 않을 경우 신규 규칙을 삽입합니다.
     *
     * @param channelName 판매 채널명
     * @param type 규칙 유형
     * @param value 규칙 값
     * @param msg 경고/안내 메시지
     */
    private void seedRule(String channelName, String type, String value, String msg) {
        java.util.List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM sales_channels WHERE name = ?", Long.class, channelName);
        if (ids.isEmpty()) {
            log.debug("Channel '{}' not found yet; skipping rule seed.", channelName);
            return;
        }
        Long channelId = ids.get(0);
        Integer exists = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM channel_packaging_rules WHERE channel_id = ? AND rule_type = ? AND rule_value = ?",
            Integer.class, channelId, type, value
        );
        if (exists != null && exists == 0) {
            jdbcTemplate.update(
                "INSERT INTO channel_packaging_rules (channel_id, rule_type, rule_value, warning_message, updated_by) VALUES (?, ?, ?, ?, ?)",
                channelId, type, value, msg, "SYSTEM"
            );
        }
    }

    /** 레거시 `product_channels` 데이터를 관계형 `product_sales_channels` 테이블로 이관합니다. */
    private void migrateProductChannels() {
        log.info("Migrating legacy product channels to relational model...");
        Integer legacyTableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE LOWER(table_name) = 'product_channels'",
                Integer.class);
        if (legacyTableCount == null || legacyTableCount == 0) {
            log.info("Legacy table 'product_channels' not present; nothing to migrate.");
            return;
        }
        jdbcTemplate.execute("INSERT INTO product_sales_channels (product_id, channel_id) " +
                "SELECT pc.product_id, sc.id " +
                "FROM product_channels pc " +
                "JOIN sales_channels sc ON sc.name = pc.channels " +
                "WHERE NOT EXISTS (SELECT 1 FROM product_sales_channels psc WHERE psc.product_id = pc.product_id AND psc.channel_id = sc.id)");
        log.info("Legacy channel data migration completed.");
    }

    /** 금일 입고 데이터가 없을 경우 테스트용 입고 및 클레임 샘플 데이터를 삽입합니다. */
    private void checkAndBackfillInboundData() {
        try {
            Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM wms_inbound WHERE inbound_date >= CURRENT_DATE", 
                Integer.class
            );

            if (count != null && count == 0) {
                log.info("Starting data backfill...");
                String insertSql = "INSERT INTO wms_inbound " +
                        "(grn_number, item_code, product_name, quantity, manufacturer, inbound_date, " +
                        "overall_status, inbound_inspection_status, inbound_inspection_result, " +
                        "control_sample_status, final_inspection_result, is_deleted) " +
                        "VALUES (?, ?, ?, ?, ?, CURRENT_TIMESTAMP, ?, ?, ?, ?, ?, false)";

                jdbcTemplate.update(insertSql, "GRN-2026-001", "PRD-001", "프리미엄 세럼 (샘플)", 500, "더파운더즈", 
                                   "STEP1_WAITING", "검사 대기", "판정 중", "검사 대기", "판정 중");
                
                jdbcTemplate.update(insertSql, "GRN-2026-002", "PRD-002", "수분 크림 (성전제조)", 300, "성전제조", 
                                   "STEP5_FINAL_COMPLETE", "검사 완료", "적합", "검사 완료", "적합");
                
                // Sample claim
                jdbcTemplate.execute("INSERT INTO claims (claim_number, item_code, product_name, manufacturer, receipt_date, quality_status, mfr_status, mfr_termination_date, is_deleted, shared_with_manufacturer) " +
                    "VALUES ('CLM-TEST-001', 'AA00061', '모이스처 립밤 (알림 테스트)', '한국콜마', CURRENT_DATE, '4. 클레임 종결', '5단계 (종결)', CURRENT_DATE, false, false)");

                log.info("Inbound sample data inserted successfully.");
            }
        } catch (Exception e) {
            log.warn("Inbound backfill failed: {}", e.getMessage());
        }
    }

    /** ADMIN 및 QUALITY 역할에 기본 허용 권한 목록이 비어 있으면 초기 권한을 부여합니다. */
    private void seedRolePermissions() {
        try {
            log.info("Seeding Role Permissions for ADMIN and QUALITY...");
            String adminPermissions = "[\"AUDIT_DISCLOSE_MANAGE\", \"PRODUCT_DISCLOSE_MANAGE\", \"PRODUCT_MASTER_MANAGE\", \"DASHBOARD_QUALITY_VIEW\", \"BOM_VIEW\"]";
            jdbcTemplate.update("UPDATE roles SET allowed_permissions = ? WHERE role_key IN ('ROLE_ADMIN', 'ROLE_QUALITY') AND (allowed_permissions IS NULL OR allowed_permissions = '[]' OR allowed_permissions = '')", adminPermissions);
        } catch (Exception e) {
            log.warn("Role Permissions seeding failed: {}", e.getMessage());
        }
    }

    /** 로컬 개발용 기본 계정(admin, qa, ko, device)을 생성합니다. */
    private void seedUsers() {
        try {
            log.info("Seeding initial users for local development...");
            
            // Check if admin exists
            Integer adminCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE username = 'admin'", Integer.class);
            if (adminCount != null && adminCount == 0) {
                log.info("Creating default 'admin' user...");
                String encodedPw = passwordEncoder.encode("admin");
                jdbcTemplate.update(
                    "INSERT INTO users (username, password, name, company_name, department, role, enabled, locked, failed_attempts, password_reset_required, created_at) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                    "admin", encodedPw, "시스템 관리자", "더파운더즈", "관리팀", "ROLE_ADMIN", true, false, 0, false
                );
            }

            // Seed other essential local users
            seedLocalUser("qa", "qa", "품질담당자", "더파운더즈", "품질팀", "ROLE_QUALITY");
            seedLocalUser("ko", "ko", "제조사담당자", "한국콜마", "영업팀", "ROLE_MANUFACTURER");
            seedLocalUser("device", "device", "디바이스담당자", "더파운더즈", "의료기기팀", "ROLE_DEVICE");
            
        } catch (Exception e) {
            log.warn("User seeding failed: {}", e.getMessage());
        }
    }

    /**
     * 지정된 사용자명이 존재하지 않을 경우 비밀번호를 인코딩하여 로컬 계정을 생성합니다.
     *
     * @param username 로그인 아이디
     * @param rawPw 평문 비밀번호
     * @param name 사용자 이름
     * @param company 소속 회사명
     * @param dept 소속 부서명
     * @param role 부여할 권한 코드
     */
    private void seedLocalUser(String username, String rawPw, String name, String company, String dept, String role) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users WHERE username = ?", Integer.class, username);
        if (count != null && count == 0) {
            String encodedPw = passwordEncoder.encode(rawPw);
            jdbcTemplate.update(
                "INSERT INTO users (username, password, name, company_name, department, role, enabled, locked, failed_attempts, password_reset_required, created_at) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                username, encodedPw, name, company, dept, role, true, false, 0, false
            );
        }
    }

    /** 제조사 Audit 템플릿, 점검 그룹 및 세부 점검 항목 초기 데이터를 시딩합니다. */
    private void seedAuditTemplates() {
        try {
            Integer templateCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM audit_templates", Integer.class);
            if (templateCount != null && templateCount > 0) {
                log.info("Audit templates already seeded ({} found). Skipping.", templateCount);
                return;
            }

            log.info("Seeding Audit Templates, Groups, and Items...");

            String[][] initialTemplates = {
                {"화장품 제조사 Audit", "화장품"},
                {"공산품 제조사 Audit", "공산품"},
                {"화장품 용기 제조사 Audit", "화장품"},
                {"사료 제조사 Audit", "사료"},
                {"동물용 의약외품 제조사 Audit", "동물용의약외품"}
            };

            for (String[] data : initialTemplates) {
                jdbcTemplate.update(
                    "INSERT INTO audit_templates (classification_name, target_category, active, is_active, created_at) VALUES (?, ?, TRUE, TRUE, CURRENT_TIMESTAMP)",
                    data[0], data[1]
                );
            }

            // 2. 각 분류별 6개 점검항목 그룹 생성
            String[] groupNames = {"운영관리", "위생관리", "공정관리", "품질관리", "교육관리", "클레임관리"};

            for (String[] data : initialTemplates) {
                String classification = data[0];
                Long templateId = jdbcTemplate.queryForObject(
                    "SELECT id FROM audit_templates WHERE classification_name = ?",
                    Long.class, classification
                );
                int order = 1;
                for (String groupName : groupNames) {
                    jdbcTemplate.update(
                        "INSERT INTO audit_template_groups (template_id, group_name, display_order) VALUES (?, ?, ?)",
                        templateId, groupName, order++
                    );
                }
            }

            // 3. 각 그룹별 5개 세부항목 생성
            // 그룹별 기본 세부항목 템플릿
            String[][] itemTemplates = {
                // 운영관리
                {"조직도 및 업무분장 문서 관리 상태", "제조공정 표준작업지시서(SOP) 보유 여부", "작업일지/제조기록서 작성 및 보관 상태", "원자재 입출고 관리 대장 기록 여부", "설비 점검 및 유지보수 계획 수립 여부"},
                // 위생관리
                {"작업장 바닥, 벽, 천장의 청결 상태", "작업자의 위생복, 위생모, 위생화 착용 준수", "제조 설비 및 도구의 세척/소독 관리 상태", "폐기물 처리 및 보관 구역의 격리 상태", "외부 오염물질 유입 방지(방충/방서) 시설 관리"},
                // 공정관리
                {"원료 칭량 절차 및 기록 관리", "제조 공정별 온도/습도 모니터링", "반제품 보관 조건 적정성", "충전/포장 공정 중 이물 관리", "공정 변경 시 검증(Validation) 절차 이행"},
                // 품질관리
                {"원자재 입고 검사 기준 및 실행 여부", "제품 출하 검사 기준 및 기록 관리", "시험 장비 교정 및 관리 상태", "보관 검체(보존 시료) 관리 여부", "부적합품 처리 절차 및 기록"},
                // 교육관리
                {"신규 입사자 위생/안전 교육 실시 여부", "정기 직무 교육 계획 및 실행", "교육 이수 기록 보관 상태", "GMP/ISO 관련 교육 실시 여부", "비상 상황 대응 훈련 실시 여부"},
                // 클레임관리
                {"클레임 접수 및 처리 절차 문서화 여부", "클레임 원인 분석 보고서 작성 여부", "시정/예방 조치(CAPA) 이행 기록", "클레임 이력 데이터베이스 관리 상태", "고객 불만 피드백 반영 프로세스 운영"}
            };

            // 모든 그룹에 대해 세부항목 삽입
            for (String[] data : initialTemplates) {
                String classification = data[0];
                Long templateId = jdbcTemplate.queryForObject(
                    "SELECT id FROM audit_templates WHERE classification_name = ?",
                    Long.class, classification
                );

                for (int gIdx = 0; gIdx < groupNames.length; gIdx++) {
                    Long groupId = jdbcTemplate.queryForObject(
                        "SELECT id FROM audit_template_groups WHERE template_id = ? AND group_name = ?",
                        Long.class, templateId, groupNames[gIdx]
                    );

                    String[] items = itemTemplates[gIdx];
                    for (int iIdx = 0; iIdx < items.length; iIdx++) {
                        jdbcTemplate.update(
                            "INSERT INTO audit_template_items (group_id, item_content, display_order, active, is_active) VALUES (?, ?, ?, TRUE, TRUE)",
                            groupId, items[iIdx], iIdx + 1
                        );
                    }
                }
            }

            log.info("Audit 시딩 완료: {} 분류, {} 그룹, {} 세부항목",
                initialTemplates.length,
                initialTemplates.length * groupNames.length,
                initialTemplates.length * groupNames.length * 5);

        } catch (Exception e) {
            log.warn("Audit templates seeding failed: {}", e.getMessage());
        }
    }

    /** `manufacturer_code`가 비어 있는 제조사 레코드에 식별번호 또는 `M-{id}` 코드를 소급 채웁니다. */
    private void backfillManufacturerCodes() {
        try {
            log.info("Backfilling Manufacturer Codes (NULL/Empty values)...");
            // 1. identification_code가 있으면 그걸로 채움
            jdbcTemplate.update(
                "UPDATE manufacturers SET manufacturer_code = identification_code " +
                "WHERE (manufacturer_code IS NULL OR manufacturer_code = '') " +
                "AND (identification_code IS NOT NULL AND identification_code != '')"
            );
            // 2. 그래도 빈 값이면 M-{id} 형태로 기본값 생성
            jdbcTemplate.update(
                "UPDATE manufacturers SET manufacturer_code = CONCAT('M-', CAST(id AS VARCHAR)) " +
                "WHERE manufacturer_code IS NULL OR manufacturer_code = ''"
            );
            log.info("Manufacturer codes backfilled successfully.");
        } catch (Exception e) {
            log.warn("Manufacturer code backfill failed: {}", e.getMessage());
        }
    }

    /** `manufacturer_categories` 테이블 상태를 점검하고 기본 제조사 구분 데이터를 시딩합니다. */
    private void seedManufacturerCategories() {
        try {
            log.info("Checking Manufacturer Categories Table...");
            // Try a simple select to see if table is healthy
            jdbcTemplate.queryForList("SELECT id, name, is_active FROM manufacturer_categories LIMIT 1");
        } catch (Exception e) {
            log.warn("Manufacturer categories table missing or corrupted, recreating: {}", e.getMessage());
            try {
                jdbcTemplate.execute("DROP TABLE IF EXISTS manufacturer_categories");
                jdbcTemplate.execute("CREATE TABLE manufacturer_categories (" +
                    "id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY, " +
                    "name VARCHAR(255) NOT NULL UNIQUE, " +
                    "active BOOLEAN DEFAULT TRUE, " +
                    "is_active BOOLEAN DEFAULT TRUE, " +
                    "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
            } catch (Exception e2) {
                log.error("Failed to recreate manufacturer_categories table: {}", e2.getMessage());
            }
        }

        try {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM manufacturer_categories", Integer.class);
            if (count != null && count > 0) return;

            log.info("Seeding Initial Manufacturer Categories...");
            String[] categories = {"화장품", "공산품", "부자재(용기)", "사료", "동물용 의약외품"};
            for (String cat : categories) {
                jdbcTemplate.update(
                    "INSERT INTO manufacturer_categories (name, is_active, created_at) VALUES (?, TRUE, CURRENT_TIMESTAMP)",
                    cat
                );
            }
        } catch (Exception e) {
            log.warn("Manufacturer categories seeding failed: {}", e.getMessage());
        }
    }
}
