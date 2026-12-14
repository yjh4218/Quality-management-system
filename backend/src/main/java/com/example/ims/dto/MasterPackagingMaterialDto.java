package com.example.ims.dto;

import lombok.Data;
import java.time.LocalDateTime;

/**
 * [기능 정의] 마스터 포장재(단상자/용기/라벨 등) 정보 요청·응답 DTO
 * [사용 위치] MasterDataController (/api/master/packaging-materials) 및 포장재 마스터 관리 화면
 * [주의사항] weight(g), thickness(mm/㎛) 단위 및 다층 구조(isMultiLayer) 사양 포함
 */
@Data
public class MasterPackagingMaterialDto {
    /** 마스터 포장재 ID */
    private Long id;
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
    /** 중량 (g) */
    private Double weight;
    /** 두께 */
    private Double thickness;
    /** 재질 */
    private String material;
    /** 포장재 제조사 */
    private String manufacturer;
    /** 규격 치수 */
    private String specification;
    /** 코팅 사양 */
    private String coatingSpec;
    /** 인쇄 사양 */
    private String printingSpec;
    /** 접착 사양 */
    private String adhesiveSpec;
    /** 후가공 사양 */
    private String postProcessingSpec;
    /** 다층(합지) 구조 여부 */
    private Boolean isMultiLayer;
    /** 포장재 이미지 저장 경로 */
    private String imagePath;
    /** 최종 수정자 */
    private String updatedBy;
    /** 최종 수정 일시 */
    private LocalDateTime updatedAt;
}
