package com.example.ims.service;

import com.example.ims.dto.DataTransferDto;
import com.example.ims.entity.SystemPageGuide;
import com.example.ims.repository.AuditLogRepository;
import com.example.ims.repository.BomCategoryRepository;
import com.example.ims.repository.BrandRepository;
import com.example.ims.repository.ClaimHistoryRepository;
import com.example.ims.repository.ClaimRepository;
import com.example.ims.repository.DashboardLayoutRepository;
import com.example.ims.repository.ManufacturerRepository;
import com.example.ims.repository.MasterPackagingMaterialRepository;
import com.example.ims.repository.PackagingMethodTemplateRepository;
import com.example.ims.repository.PackagingSpecificationRepository;
import com.example.ims.repository.ProductHistoryRepository;
import com.example.ims.repository.ProductRepository;
import com.example.ims.repository.ProductionAuditHistoryRepository;
import com.example.ims.repository.ProductionAuditRepository;
import com.example.ims.repository.QualityReportRepository;
import com.example.ims.repository.RoleRepository;
import com.example.ims.repository.SalesChannelRepository;
import com.example.ims.repository.SystemPageGuideRepository;
import com.example.ims.repository.UserRepository;
import com.example.ims.repository.WmsInboundHistoryRepository;
import com.example.ims.repository.WmsInboundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * 시스템 데이터 일괄 이관(Bulk Import), 스키마 핫픽스 및 페이지 가이드 동기화를 담당하는 데이터 전송 서비스입니다.
 *
 * <p><b>[기능 정의]</b><br>
 * 외부/로컬(H2) 데이터를 운영 DB(PostgreSQL/Supabase)로 일괄 이관하고,
 * {@link SystemPageGuide} 데이터의 Upsert 또는 전체 초기화 적재를 수행합니다.</p>
 *
 * <p><b>[주요 역할]</b></p>
 * <ul>
 *   <li>이관 대상 테이블 전체 TRUNCATE 후 참조 무결성 순서에 따른 6단계 배치 적재</li>
 *   <li>{@code entityManager.flush()/clear()}를 통한 대용량 배치 메모리 관리</li>
 *   <li>{@code system_page_guides} 테이블 스키마 핫픽스 및 {@code page_key} 기반 Upsert/초기화</li>
 *   <li>마지막 마이그레이션 상태 및 오류 메시지 추적</li>
 * </ul>
 *
 * <p><b>[트랜잭션/보안/성능 정책]</b></p>
 * <ul>
 *   <li>{@code importData} 및 가이드 동기화는 {@code @Transactional}로 원자성 보장</li>
 *   <li>{@code truncateAllTables()}에서 {@code flyway_schema_history}, {@code spring_session} 등 시스템 테이블은 제외</li>
 * </ul>
 *
 * <p><b>[연관 컴포넌트]</b><br>
 * {@link EntityManager}, {@link JdbcTemplate}, {@link SystemPageGuideRepository} 외 도메인 Repository 일체</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DataTransferService {

    private final EntityManager entityManager;
    private final JdbcTemplate jdbcTemplate;
    private final UserRepository userRepository;
    private final BrandRepository brandRepository;
    private final ManufacturerRepository manufacturerRepository;
    private final ProductRepository productRepository;
    private final WmsInboundRepository inboundRepository;
    private final ClaimRepository claimRepository;
    private final PackagingSpecificationRepository packagingSpecRepository;
    private final PackagingMethodTemplateRepository templateRepository;
    private final MasterPackagingMaterialRepository materialRepository;

    // Additional repositories
    private final SalesChannelRepository salesChannelRepository;
    private final RoleRepository roleRepository;
    private final ProductionAuditRepository productionAuditRepository;
    private final ProductionAuditHistoryRepository productionAuditHistoryRepository;
    private final BomCategoryRepository bomCategoryRepository;
    private final ClaimHistoryRepository claimHistoryRepository;
    private final ProductHistoryRepository productHistoryRepository;
    private final WmsInboundHistoryRepository wmsInboundHistoryRepository;
    private final AuditLogRepository auditLogRepository;
    private final DashboardLayoutRepository dashboardLayoutRepository;
    private final QualityReportRepository qualityReportRepository;
    
    // V15: SystemPageGuideRepository re-enabled after clean schema sweep
    private final SystemPageGuideRepository systemPageGuideRepository;

    private String lastError = "No errors yet.";
    private String lastStatus = "Idle";

    /**
     * 마지막 데이터 이관 작업의 진행 상태 문자열을 반환합니다.
     *
     * @return 상태 문자열 (Idle, Starting..., Success, Failed 등)
     */
    public String getMigrationStatus() { return lastStatus; }

    /**
     * 마지막 데이터 이관 작업에서 발생한 오류 메시지를 반환합니다.
     *
     * @return 오류 메시지 문자열
     */
    public String getMigrationError() { return lastError; }

    /**
     * {@code page_guides} 및 {@code system_page_guides} 테이블을 정리하고 최신 스키마로 재생성합니다.
     */
    public void applySchemaHotfixes() {
        log.info(">>>> [TRANSFER] Applying V14 Clean Sweep...");
        try {
            jdbcTemplate.execute("DROP TABLE IF EXISTS page_guides CASCADE");
            jdbcTemplate.execute("DROP TABLE IF EXISTS system_page_guides CASCADE");
            
            jdbcTemplate.execute(
                "CREATE TABLE system_page_guides (" +
                "id SERIAL PRIMARY KEY, " +
                "page_key VARCHAR(255) NOT NULL UNIQUE, " +
                "title VARCHAR(255) NOT NULL, " +
                "sections_json TEXT, " +
                "created_at TIMESTAMP" +
                ")"
            );
            log.info(">>>> [TRANSFER] Clean sweep complete.");
        } catch (Exception e) {
            log.error(">>>> [TRANSFER] Clean sweep FAILED: {}", e.getMessage());
        }
    }

    /**
     * 기존 데이터를 모두 비운 뒤 전달된 {@link DataTransferDto}의 모든 도메인 데이터를 참조 순서대로 일괄 적재합니다.
     *
     * @param data 이관할 전체 도메인 데이터 DTO
     */
    @Transactional
    public void importData(DataTransferDto data) {
        lastStatus = "Starting...";
        lastError = null;
        log.info(">>>> [TRANSFER] STARTING BULK DATA IMPORT (V14)...");

        try {
            truncateAllTables();
            lastStatus = "Truncation complete";

            // 1. Core Metadata
            if (data.getBrands() != null) brandRepository.saveAll(data.getBrands());
            if (data.getManufacturers() != null) manufacturerRepository.saveAll(data.getManufacturers());
            if (data.getSalesChannels() != null) salesChannelRepository.saveAll(data.getSalesChannels());
            if (data.getRoles() != null) roleRepository.saveAll(data.getRoles());
            if (data.getBomCategories() != null) bomCategoryRepository.saveAll(data.getBomCategories());
            
            entityManager.flush();
            entityManager.clear();
            
            // 2. Users
            if (data.getUsers() != null) userRepository.saveAll(data.getUsers());
            
            entityManager.flush();
            entityManager.clear();
            
            // 3. Products
            if (data.getProducts() != null) productRepository.saveAll(data.getProducts());
            
            entityManager.flush();
            entityManager.clear();

            // 4. Transactional Data
            if (data.getInbounds() != null) inboundRepository.saveAll(data.getInbounds());
            if (data.getClaims() != null) claimRepository.saveAll(data.getClaims());
            if (data.getProductionAudits() != null) productionAuditRepository.saveAll(data.getProductionAudits());
            
            entityManager.flush();
            entityManager.clear();

            // 5. Secondary Data & Specs
            if (data.getMasterMaterials() != null) {
                materialRepository.saveAll(data.getMasterMaterials());
            }
            
            entityManager.flush();
            entityManager.clear();

            if (data.getPackagingSpecs() != null) packagingSpecRepository.saveAll(data.getPackagingSpecs());
            if (data.getMethodTemplates() != null) templateRepository.saveAll(data.getMethodTemplates());
            if (data.getDashboardLayouts() != null) dashboardLayoutRepository.saveAll(data.getDashboardLayouts());
            
            // V15: SystemPageGuides restored
            if (data.getSystemPageGuides() != null) systemPageGuideRepository.saveAll(data.getSystemPageGuides());
            
            if (data.getQualityReports() != null) qualityReportRepository.saveAll(data.getQualityReports());
            
            entityManager.flush();
            entityManager.clear();

            // 6. History & Logs
            if (data.getProductionAuditHistories() != null) productionAuditHistoryRepository.saveAll(data.getProductionAuditHistories());
            if (data.getClaimHistories() != null) claimHistoryRepository.saveAll(data.getClaimHistories());
            if (data.getProductHistories() != null) productHistoryRepository.saveAll(data.getProductHistories());
            if (data.getWmsInboundHistories() != null) wmsInboundHistoryRepository.saveAll(data.getWmsInboundHistories());
            if (data.getAuditLogs() != null) auditLogRepository.saveAll(data.getAuditLogs());
            
            entityManager.flush();
            entityManager.clear();
            
            log.info(">>>> [TRANSFER] IMPORT COMPLETED SUCCESSFULLY.");
            lastStatus = "Success";
        } catch (Exception e) {
            lastStatus = "Failed";
            lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
            log.error("Transfer failed: ", e);
            throw e;
        }
    }

    /**
     * Flyway 및 Spring Session 테이블을 제외한 public 스키마의 모든 기본 테이블을 TRUNCATE합니다.
     */
    private void truncateAllTables() {
        java.util.List<String> existingTables = jdbcTemplate.queryForList(
            "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE'",
            String.class
        );
        java.util.Set<String> excludeTables = java.util.Set.of("flyway_schema_history", "spring_session", "spring_session_attributes");
        java.util.List<String> tablesToTruncate = existingTables.stream()
            .filter(t -> !excludeTables.contains(t))
            .collect(java.util.stream.Collectors.toList());
        
        if (!tablesToTruncate.isEmpty()) {
            String truncateSql = "TRUNCATE TABLE " + String.join(", ", tablesToTruncate) + " RESTART IDENTITY CASCADE";
            jdbcTemplate.execute(truncateSql);
        }
    }

    /**
     * [추가 업데이트 전용] page_key 기준 upsert 방식으로 SystemPageGuide 데이터를 추가/갱신합니다.
     * 기존 데이터를 삭제하지 않으며, 동일 page_key가 있으면 업데이트, 없으면 삽입합니다.
     * 추후 별도 DB가 업데이트될 때 이 메서드를 호출하십시오.
     *
     * @param guides Upsert할 페이지 가이드 목록
     * @return 처리 결과(inserted, updated, total) 맵
     */
    @Transactional
    public Map<String, Object> upsertPageGuides(List<SystemPageGuide> guides) {
        if (guides == null || guides.isEmpty()) {
            return Map.of("status", "skipped", "count", 0, "message", "No guides provided.");
        }

        int inserted = 0;
        int updated = 0;

        for (SystemPageGuide guide : guides) {
            // ID를 null로 리셋하여 기존 DB ID와 충돌 방지
            guide.setId(null);

            java.util.Optional<SystemPageGuide> existing = systemPageGuideRepository.findByPageKey(guide.getPageKey());
            if (existing.isPresent()) {
                SystemPageGuide toUpdate = existing.get();
                toUpdate.setTitle(guide.getTitle());
                toUpdate.setSectionsJson(guide.getSectionsJson());
                systemPageGuideRepository.save(toUpdate);
                updated++;
            } else {
                systemPageGuideRepository.save(guide);
                inserted++;
            }
        }

        log.info("[PAGE GUIDE UPSERT] inserted={}, updated={}", inserted, updated);
        return Map.of(
            "status", "success",
            "inserted", inserted,
            "updated", updated,
            "total", guides.size()
        );
    }

    /**
     * 현재 DB에 저장된 전체 페이지 가이드 목록을 조회합니다.
     *
     * @return {@link SystemPageGuide} 목록
     */
    public List<SystemPageGuide> getPageGuides() {
        return systemPageGuideRepository.findAll();
    }

    /**
     * [1회성 마이그레이션 전용] 기존 페이지 가이드 데이터를 전체 삭제 후 전달된 데이터로 교체합니다.
     *
     * @param guides 새로 적재할 페이지 가이드 목록
     */
    @Transactional
    public void upsertPageGuidesWithReset(List<SystemPageGuide> guides) {
        log.info("[PAGE GUIDE MIGRATE] Deleting all existing page guides...");
        systemPageGuideRepository.deleteAll();
        systemPageGuideRepository.flush();

        if (guides == null || guides.isEmpty()) {
            log.warn("[PAGE GUIDE MIGRATE] No guides to insert. Done.");
            return;
        }

        // 각 가이드의 ID를 null로 초기화하여 DB auto-generate ID를 사용
        guides.forEach(g -> g.setId(null));
        systemPageGuideRepository.saveAll(guides);
        log.info("[PAGE GUIDE MIGRATE] Successfully inserted {} page guides.", guides.size());
    }
}
