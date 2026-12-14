package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 규제 성분의 국가별·제품유형별 세부 배합 한도 정보 DTO
 * [사용 위치] IngredientController 및 전성분 규제 상세 모달
 * [주의사항] limitPercent는 백분율(%) 한도이며 isManual=true이면 수동 등록된 기준
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class IngredientLimitDetailDto {
    /** 한도 상세 레코드 ID */
    private Long id;
    /** 국가 코드 (KR, EU, CN, US, JP 등) */
    private String country;
    /** 제품 유형 (LEAVE_ON, RINSE_OFF 등) */
    private String productType;
    /** 최대 허용 배합 한도 (%) */
    private Double limitPercent;
    /** 세부 사용 제한 조건 텍스트 */
    private String conditionText;
    /** 관리자 수동 등록 여부 */
    private boolean isManual;
}
