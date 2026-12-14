package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * [기능 정의] 글로벌 규제 성분 마스터 및 국가별 배합 한도 상세 수정 요청 DTO
 * [사용 위치] IngredientController (PUT /api/ingredients/{id}) 및 성분 규제 관리 모달
 * [주의사항] *Limit 필드는 % 단위이며 ingredientLimitDetails는 JSON 키 "ingredient_limit_details"로 매핑
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegulatoryIngredientUpdateDto {
    /** 국문 성분명 */
    private String koreanName;
    /** CAS 번호 */
    private String casNumber;
    
    /** 한국(KR) 규제 상태 */
    private String krStatus;
    /** 한국 배합 한도 (%) */
    private Double krLimit;
    
    /** 유럽(EU) 규제 상태 */
    private String euStatus;
    /** 유럽 배합 한도 (%) */
    private Double euLimit;
    
    /** 중국(CN) 규제 상태 */
    private String cnStatus;
    /** 중국 배합 한도 (%) */
    private Double cnLimit;
    
    /** 미국(US) 규제 상태 */
    private String usStatus;
    /** 미국 배합 한도 (%) */
    private Double usLimit;
    
    /** 일본(JP) 규제 상태 */
    private String jpStatus;
    /** 일본 배합 한도 (%) */
    private Double jpLimit;
    
    /** 비고 */
    private String remarks;
    
    /** 국가별·제품유형별 세부 한도 목록 (JSON 키: ingredient_limit_details) */
    @JsonProperty("ingredient_limit_details")
    @Builder.Default
    private List<IngredientLimitDetailDto> ingredientLimitDetails = new ArrayList<>();
}
