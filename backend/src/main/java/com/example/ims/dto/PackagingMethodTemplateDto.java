package com.example.ims.dto;

import com.example.ims.entity.ProductType;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * [기능 정의] 제품 유형별 표준 포장공정(포장 방법) 템플릿 DTO
 * [사용 위치] MasterDataController (/api/master/packaging-templates) 및 포장공정 템플릿 관리 화면
 * [주의사항] productType별로 1개의 표준 포장공정 설명 매핑
 */
@Data
public class PackagingMethodTemplateDto {
    /** 템플릿 ID */
    private Long id;
    /** 제품 유형 (스킨케어/메이크업/기획세트 등) */
    private ProductType productType;
    /** 표준 포장공정 설명 본문 */
    private String methodDescription;
    /** 최종 수정자 */
    private String updatedBy;
    /** 최종 수정 일시 */
    private LocalDateTime updatedAt;
}
