package com.example.ims.dto;

import com.example.ims.entity.ProductType;
import java.time.LocalDateTime;

/**
 * [기능 정의] 제품코드 마스터 목록 조회용 N+1 방지 JPQL 프로젝션 레코드 DTO
 * [사용 위치] ProductRepository / ProductController (/api/products) 및 제품코드 마스터 그리드
 * [주의사항] 치수(width/length/height)는 mm, 중량(weight*)은 g, shelfLifeMonths는 개월 단위
 */
public record ProductSummaryRecord(
    /** 제품 ID */
    Long id,
    /** 품목 코드 */
    String itemCode,
    /** 국문 제품명 */
    String productName,
    /** 영문 제품명 */
    String englishProductName,
    /** 제품 유형 열거형 */
    ProductType productType,
    /** 브랜드명 */
    String brandName,
    /** 제조사명 */
    String manufacturerName,
    /** 사용기한/유통기한 (개월) */
    Integer shelfLifeMonths,
    /** 전성분 문자열 */
    String ingredients,
    /** 마스터(기준) 품목 여부 */
    Boolean isMaster,
    /** 활성 사용 여부 */
    Boolean active,
    /** 기획세트 여부 */
    Boolean isPlanningSet,
    /** 등록 일시 */
    LocalDateTime createdAt,
    
    // Dimensions
    /** 체적 확정 상태 (가안/확정 등) */
    String dimensionsStatus,
    /** 단품/단상자 가로 (mm) */
    Double width,
    /** 단품/단상자 세로 (mm) */
    Double length,
    /** 단품/단상자 높이 (mm) */
    Double height,
    /** 단품 중량 문자열 */
    String weight,
    
    // Logistical Info
    /** 인박스 입수량 (EA) */
    Integer inboxQuantity,
    /** 인박스 중량 (kg/g) */
    Double inboxWeight,
    /** 아웃박스 입수량 (EA) */
    Integer outboxQuantity,
    /** 아웃박스 중량 (kg/g) */
    Double outboxWeight,
    /** 팔레트 적재 수량 (EA) */
    Integer palletQuantity,
    
    // Packaging Materials
    /** 본체 재질 */
    String materialBody,
    /** 본체 중량 (g) */
    Double weightBody,
    /** 라벨 재질 */
    String materialLabel,
    /** 라벨 중량 (g) */
    Double weightLabel,
    /** 캡 재질 */
    String materialCap,
    /** 캡 중량 (g) */
    Double weightCap,
    /** 실링 재질 */
    String materialSealing,
    /** 실링 중량 (g) */
    Double weightSealing,
    /** 펌프 재질 */
    String materialPump,
    /** 펌프 중량 (g) */
    Double weightPump,
    /** 단상자(외박스) 재질 */
    String materialOuterBox,
    /** 단상자 중량 (g) */
    Double weightOuterBox,
    /** 도구/스패출러 등 재질 */
    String materialTool,
    /** 도구 중량 (g) */
    Double weightTool,
    /** 완충재/패킹 재질 */
    String materialPacking,
    /** 완충재 중량 (g) */
    Double weightPacking,
    /** 기타 부자재 재질 */
    String materialEtc,
    /** 기타 부자재 중량 (g) */
    Double weightEtc,
    
    // Packaging Manufacturers & Remarks
    /** 용기 제조사 */
    String manufacturerContainer,
    /** 라벨 제조사 */
    String manufacturerLabel,
    /** 단상자 제조사 */
    String manufacturerOuterBox,
    /** 기타 부자재 제조사 */
    String manufacturerEtc,
    /** 자재 비고 */
    String materialRemarks
) {
}
