package com.example.ims.dto;

import lombok.Data;

/**
 * [기능 정의] 포장사양서 내 개별 포장재 BOM 항목 요청·응답 DTO
 * [사용 위치] PackagingSpecificationController 및 포장사양서 BOM 탭
 * [주의사항] componentName/material/manufacturer는 마스터 포장재 참조값, specification/usageCount는 사양서 개별값
 */
@Data
public class PackagingSpecBomItemDto {
    /** BOM 항목 ID */
    private Long id;
    /** 참조 마스터 포장재 ID */
    private Long masterMaterialId;
    /** 구성품명 (마스터 포장재 참조) */
    private String componentName; // From master
    /** 재질 (마스터 포장재 참조) */
    private String material; // From master
    /** 제조사 (마스터 포장재 참조) */
    private String manufacturer; // From master
    /** 개별 규격 (사양서 인스턴스 필드) */
    private String specification; // Instance field
    /** 단위 소요량 (사양서 인스턴스 필드) */
    private Double usageCount; // Instance field
    /** 정렬 순서 */
    private Integer sortOrder;
}
