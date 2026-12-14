package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 제품코드별 포장재 BOM 및 포장사양서 통합 조회 응답 DTO (EU PPWR / 규제 대응용)
 * [사용 위치] PackagingSpecificationController 및 포장재 BOM 통합 조회 화면
 * [주의사항] weight(g), thickness(mm/㎛) 단위 및 제품-사양서-BOM 3계층 플랫 조인 구조
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProductBomSummaryDto {
    // 1. 제품 정보
    /** 제품 ID */
    private Long productId;
    /** 품목 코드 */
    private String itemCode;
    /** 국문 제품명 */
    private String productName;
    /** 영문 제품명 */
    private String englishProductName;
    /** 브랜드명 */
    private String brandName;
    /** 제품 제조사명 */
    private String productManufacturer;

    // 2. 포장 사양서 정보
    /** 포장사양서 ID */
    private Long packagingSpecId;
    /** 사양서 버전 */
    private Integer specVersion;
    /** 인박스 입수량 (EA) */
    private Integer inboxQty;
    /** 아웃박스 입수량 (EA) */
    private Integer outboxQty;
    /** 인박스 규격 (mm) */
    private String inboxSize;
    /** 아웃박스 규격 (mm) */
    private String outboxSize;
    /** 인박스 재질/유형 */
    private String inboxType;
    /** 아웃박스 재질/유형 */
    private String outboxType;
    /** 팔레트 총 적재 제품 수량 (EA) */
    private Integer palletTotalProductQty;

    // 3. 구성품 BOM 상세 정보 (PackagingSpecBomItem + MasterPackagingMaterial)
    /** 사양서 BOM 항목 ID */
    private Long bomItemId;
    /** 마스터 포장재 ID */
    private Long masterMaterialId;
    /** BOM 자재 코드 */
    private String bomCode;
    /** 구성품명 */
    private String componentName;
    /** 포장재 대분류 유형 */
    private String type;
    /** 세부 유형 */
    private String detailedType;
    /** 세부 재질 */
    private String detailedMaterial;
    /** 재질 */
    private String material;
    /** 중량 (g) */
    private Double weight;
    /** 두께 */
    private Double thickness;
    /** 개별 규격 */
    private String specification;
    /** 단위 소요량 */
    private Double usageCount;
    /** 포장재 제조사 */
    private String bomManufacturer;
    /** 정렬 순서 */
    private Integer sortOrder;
    /** 다층 구조 여부 */
    private Boolean isMultiLayer;
    /** 포장재 이미지 경로 */
    private String imagePath;
    /** 코팅 사양 */
    private String coatingSpec;
    /** 인쇄 사양 */
    private String printingSpec;
    /** 접착 사양 */
    private String adhesiveSpec;
    /** 후가공 사양 */
    private String postProcessingSpec;
}
