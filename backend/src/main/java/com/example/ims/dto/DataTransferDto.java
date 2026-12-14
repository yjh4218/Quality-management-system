package com.example.ims.dto;

import com.example.ims.entity.AuditLog;
import com.example.ims.entity.BomCategory;
import com.example.ims.entity.Brand;
import com.example.ims.entity.Claim;
import com.example.ims.entity.ClaimHistory;
import com.example.ims.entity.DashboardLayout;
import com.example.ims.entity.Manufacturer;
import com.example.ims.entity.MasterPackagingMaterial;
import com.example.ims.entity.PackagingMethodTemplate;
import com.example.ims.entity.PackagingSpecification;
import com.example.ims.entity.Product;
import com.example.ims.entity.ProductHistory;
import com.example.ims.entity.ProductionAudit;
import com.example.ims.entity.ProductionAuditHistory;
import com.example.ims.entity.QualityReport;
import com.example.ims.entity.Role;
import com.example.ims.entity.SalesChannel;
import com.example.ims.entity.SystemPageGuide;
import com.example.ims.entity.User;
import com.example.ims.entity.WmsInbound;
import com.example.ims.entity.WmsInboundHistory;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * [기능 정의] 시스템 전체 마스터/트랜잭션 데이터 백업·이관용 통합 전송 DTO
 * [사용 위치] DataSyncController 및 데이터 이관/백업 배치
 * [주의사항] 엔티티 리스트를 직접 포함하므로 관리자 전용 내부 이관 용도로만 사용
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DataTransferDto {
    /** 사용자 계정 목록 */
    private List<User> users;
    /** 브랜드 목록 */
    private List<Brand> brands;
    /** 제조사 목록 */
    private List<Manufacturer> manufacturers;
    /** 품목 마스터 목록 */
    private List<Product> products;
    /** 입고 품질 검사 목록 */
    private List<WmsInbound> inbounds;
    /** 클레임 목록 */
    private List<Claim> claims;
    /** 포장사양서 목록 */
    private List<PackagingSpecification> packagingSpecs;
    /** 포장공정 템플릿 목록 */
    private List<PackagingMethodTemplate> methodTemplates;
    /** 마스터 포장재 목록 */
    private List<MasterPackagingMaterial> masterMaterials;
    
    // Additional entities
    /** 유통 채널 목록 */
    private List<SalesChannel> salesChannels;
    /** 역할/권한 목록 */
    private List<Role> roles;
    /** 신제품 생산감리 목록 */
    private List<ProductionAudit> productionAudits;
    /** 생산감리 변경 이력 목록 */
    private List<ProductionAuditHistory> productionAuditHistories;
    /** BOM 카테고리 목록 */
    private List<BomCategory> bomCategories;
    /** 클레임 변경 이력 목록 */
    private List<ClaimHistory> claimHistories;
    /** 품목 변경 이력 목록 */
    private List<ProductHistory> productHistories;
    /** 입고 품질 변경 이력 목록 */
    private List<WmsInboundHistory> wmsInboundHistories;
    /** 시스템 감사 로그 목록 */
    private List<AuditLog> auditLogs;
    /** 대시보드 레이아웃 목록 */
    private List<DashboardLayout> dashboardLayouts;
    /** 품질 검토 보고서 목록 */
    private List<QualityReport> qualityReports;
    
    // SystemPageGuides - V15 Re-enabled after schema clean sweep
    /** 화면별 사용자 가이드 목록 */
    private List<SystemPageGuide> systemPageGuides;
}
