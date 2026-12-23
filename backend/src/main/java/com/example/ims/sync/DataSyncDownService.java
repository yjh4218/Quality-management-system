package com.example.ims.sync;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * [기능 정의] 원격 Supabase(PostgreSQL) 데이터를 로컬 H2 데이터베이스로 일괄 복제(Sync-Down)하는 서비스.
 * [주요 역할]
 * - 정의된 `TABLES` 목록 순서대로 H2 테이블을 TRUNCATE한 뒤 Supabase 데이터를 배치 INSERT합니다.
 * - H2 테이블에 존재하는 컬럼만 대소문자 무시 매칭으로 필터링하여 스키마 차이에 의한 오류를 방지합니다.
 * - 동기화 완료 후 H2의 시퀀스(Identity)를 복구하여 신규 데이터 삽입 시 PK 충돌을 방지합니다.
 * [트랜잭션/보안/성능 정책]
 * - `@Transactional` 내에서 H2 참조 무결성 검사(`REFERENTIAL_INTEGRITY`)를 일시 해제 후 복구하며, 예외 발생 시에도 무결성 설정을 재활성화합니다.
 * - `JdbcTemplate.batchUpdate`를 사용하여 대량 행 삽입 성능을 확보합니다.
 * [연관 컴포넌트] {@link DataSyncController}, {@link SupabaseSyncConfig}
 */
// 운영 DB를 로컬 H2로 내려받는 개발용 기능이라 운영 프로파일에서는 등록하지 않는다.
@org.springframework.context.annotation.Profile({"local", "dev"})
@Service
@Slf4j
public class DataSyncDownService {

    private final JdbcTemplate h2JdbcTemplate;
    private final JdbcTemplate supabaseJdbcTemplate;

    /**
     * DataSyncDownService 생성자.
     *
     * @param h2JdbcTemplate 로컬 H2 기본 JdbcTemplate
     * @param supabaseJdbcTemplate 원격 Supabase 전용 JdbcTemplate
     */
    public DataSyncDownService(
            @Qualifier("jdbcTemplate") JdbcTemplate h2JdbcTemplate,
            @Qualifier("supabaseJdbcTemplate") JdbcTemplate supabaseJdbcTemplate) {
        this.h2JdbcTemplate = h2JdbcTemplate;
        this.supabaseJdbcTemplate = supabaseJdbcTemplate;
    }

    private static final String[] TABLES = {
            "roles", "dashboard_layouts", "users", "system_page_guides",
            "manufacturers", "brands", "sales_channels", "bom_categories",
            "master_packaging_materials", "packaging_method_templates",
            "products", "product_components", "product_ingredients",
            "product_images", "product_sales_channels", "product_packaging_certificates",
            "packaging_specifications", "packaging_spec_bom_items",
            "channel_packaging_rules", "channel_sticker_images",
            "quality_reports", "wms_inbound", "wms_inbound_history",
            "claims", "claim_photos", "claim_history",
            "production_audit", "production_audit_history",
            "audit_logs", "manufacturer_files", "master_packaging_material_layers",
            "packaging_materials", "packaging_method_template_steps",
            "packaging_requests", "palette_types", "pallet_info",
            "product_history", "product_types"
    };

    /**
     * 정의된 모든 테이블의 데이터를 Supabase에서 H2로 일괄 동기화하고 시퀀스를 복구합니다.
     *
     * @throws RuntimeException 테이블 동기화 또는 무결성 처리 중 오류 발생 시
     */
    @Transactional
    public void syncDownAll() {
        log.info(">>>> [SYNC-DOWN] Starting full data migration from Supabase to H2...");

        try {
            // 1. Disable constraints in H2
            h2JdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");

            for (String table : TABLES) {
                try {
                    syncTable(table);
                } catch (Exception e) {
                    log.error(">>>> [SYNC-DOWN] Failed to sync table {}: {}", table, e.getMessage());
                    // Skip or throw based on preference. Here we throw to be safe.
                    throw e; 
                }
            }

            // 3. Re-enable constraints
            h2JdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
            
            // 4. Critical: Repair sequences in H2 so identity columns don't clash with imported data
            repairSequences();
            
            log.info(">>>> [SYNC-DOWN] Full migration completed successfully.");

        } catch (Exception e) {
            log.error(">>>> [SYNC-DOWN] Critical failure during migration: {}", e.getMessage(), e);
            try {
                h2JdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
            } catch (Exception ignore) {}
            throw new RuntimeException("Sync-down failed: " + e.getMessage(), e);
        }
    }

    /**
     * 단일 테이블의 데이터를 H2에서 비운 뒤 Supabase에서 조회하여 H2 컬럼 기준으로 배치 삽입합니다.
     *
     * @param tableName 동기화할 대상 테이블명
     */
    private void syncTable(String tableName) {
        log.info(">>>> [SYNC-DOWN] Processing table: {}", tableName);

        // 0. Verify H2 table exists
        List<String> targetColumns = getTableColumns(tableName);
        if (targetColumns.isEmpty()) {
            log.warn(">>>> [SYNC-DOWN] Table {} NOT FOUND in H2. Skipping.", tableName);
            return;
        }

        // 1. Clear H2 table
        h2JdbcTemplate.execute("TRUNCATE TABLE " + tableName);

        // 2. Fetch from Supabase
        List<Map<String, Object>> rows = supabaseJdbcTemplate.queryForList("SELECT * FROM " + tableName);
        if (rows.isEmpty()) {
            log.info(">>>> [SYNC-DOWN] Table {} is empty in Supabase. Skipping.", tableName);
            return;
        }

        log.info(">>>> [SYNC-DOWN] Table {} has {} columns in H2: {}", tableName, targetColumns.size(), targetColumns);

        // 3. Filter rows to only include columns that exist in H2
        List<Map<String, Object>> filteredRows = rows.stream().map(row -> {
            Map<String, Object> filtered = new java.util.LinkedHashMap<>();
            for (String col : targetColumns) {
                String match = findKeyIgnoreCase(row, col);
                if (match != null) {
                    filtered.put(col, row.get(match));
                }
            }
            return filtered;
        }).collect(Collectors.toList());

        if (filteredRows.isEmpty() || filteredRows.get(0).isEmpty()) {
            log.warn(">>>> [SYNC-DOWN] No matching columns found for table {}. Skipping.", tableName);
            return;
        }

        // 4. Prepare Insert query
        String columnsStr = String.join(", ", filteredRows.get(0).keySet());
        String placeholders = filteredRows.get(0).keySet().stream().map(k -> "?").collect(Collectors.joining(", "));
        String sql = String.format("INSERT INTO %s (%s) VALUES (%s)", tableName, columnsStr, placeholders);

        // 5. Batch Insert into H2
        List<Object[]> batchArgs = filteredRows.stream()
                .map(row -> row.values().toArray())
                .collect(Collectors.toList());

        h2JdbcTemplate.batchUpdate(sql, batchArgs);
        log.info(">>>> [SYNC-DOWN] Migrated {} rows into table {}", rows.size(), tableName);
    }

    /**
     * H2 데이터베이스의 PUBLIC 스키마에서 지정된 테이블의 컬럼명 목록을 조회합니다.
     *
     * @param tableName 조회할 테이블명
     * @return 컬럼명 목록
     */
    private List<String> getTableColumns(String tableName) {
        // H2 table names are usually uppercase in INFORMATION_SCHEMA
        return h2JdbcTemplate.queryForList(
                "SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME = UPPER(?) AND TABLE_SCHEMA = 'PUBLIC'",
                String.class, tableName);
    }

    private String findKeyIgnoreCase(Map<String, Object> map, String key) {
        for (String k : map.keySet()) {
            if (k.equalsIgnoreCase(key)) return k;
        }
        return null;
    }

    /**
     * 로컬 H2 데이터베이스의 PUBLIC 스키마 테이블 목록을 조회합니다.
     *
     * @return H2 테이블명 목록
     */
    public List<String> getH2Tables() {
        return h2JdbcTemplate.queryForList(
                "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = 'PUBLIC'", 
                String.class);
    }

    /**
     * 원격 Supabase 데이터베이스의 public 스키마 테이블 목록을 조회합니다.
     *
     * @return Supabase 테이블명 목록 (조회 실패 시 오류 메시지 포함 리스트)
     */
    public List<String> getSupabaseTables() {
        try {
            return supabaseJdbcTemplate.queryForList(
                    "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", 
                    String.class);
        } catch (Exception e) {
            log.error("Failed to fetch Supabase tables", e);
            return List.of("ERROR: " + e.getMessage());
        }
    }

    /** 원격에서 가져온 id 뒤부터 번호가 매겨지도록 H2 identity 시퀀스를 다시 맞춘다. */
    void repairSequences() {
        List<String> tables = h2JdbcTemplate.queryForList(
                "SELECT TABLE_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE UPPER(TABLE_SCHEMA) = 'PUBLIC' "
                        + "AND UPPER(COLUMN_NAME) = 'ID' AND IS_IDENTITY = 'YES'", String.class);
        for (String table : tables) {
            Long next = h2JdbcTemplate.queryForObject("SELECT COALESCE(MAX(id), 0) + 1 FROM " + table, Long.class);
            h2JdbcTemplate.execute("ALTER TABLE " + table + " ALTER COLUMN id RESTART WITH " + next);
        }
        log.info(">>>> [SYNC-DOWN] Repaired identity sequences for {} tables.", tables.size());
    }
}
