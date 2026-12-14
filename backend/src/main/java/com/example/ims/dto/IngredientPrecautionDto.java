package com.example.ims.dto;

import lombok.*;
import java.util.List;

/**
 * [기능 정의] 전성분 배합비 기반 사용상 주의사항 및 알레르겐 표기 자동 판정 요청·응답 DTO
 * [사용 위치] IngredientController (/api/ingredients/precautions/evaluate) 및 성분 주의사항 검토 화면
 * [주의사항] %, ppm, ppb 단위를 혼용 입력 가능하며 MANDATORY_WARNING 여부를 반환
 */
public class IngredientPrecautionDto {

    /**
     * [기능 정의] 개별 성분명 및 배합 함량 입력 항목 DTO
     * [사용 위치] EvaluateRequest.ingredients 리스트 요소
     * [주의사항] 함량은 %, ppm, ppb 중 해당하는 단위로 전달
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class IngredientInput {
        /** 국문 성분명 */
        private String korName;
        /** 영문 성분명 */
        private String engName;
        /** 국제화장품성분명 (INCI) */
        private String inciName;
        /** 배합 함량 (%) */
        private Double contentPercent;
        /** 배합 함량 (ppm) */
        private Double contentPpm;
        /** 배합 함량 (ppb) */
        private Double contentPpb;
    }

    /**
     * [기능 정의] 주의사항 일괄 판정 요청 DTO
     * [사용 위치] IngredientPrecautionDto 요청 페이로드
     * [주의사항] productCategory는 LEAVE_ON, RINSE_OFF, ALL 중 하나
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class EvaluateRequest {
        /** 판정 대상 성분 목록 */
        private List<IngredientInput> ingredients;
        /** 제품 유형 (LEAVE_ON, RINSE_OFF, ALL) */
        private String productCategory; // LEAVE_ON, RINSE_OFF, ALL
    }

    /**
     * [기능 정의] 규칙 매칭 결과 주의사항 문구 항목 DTO
     * [사용 위치] EvaluateResponse.precautions 리스트 요소
     * [주의사항] precautionType이 MANDATORY_WARNING이면 법정 필수 표기 문구
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PrecautionItem {
        /** 매칭된 주의사항 규칙 ID */
        private Long ruleId;
        /** 입력 성분명 */
        private String ingredientName;
        /** DB 매칭 표준 성분명 */
        private String matchedName;
        /** 입력 함량 (%) */
        private Double inputPercent;
        /** 입력 함량 (ppm) */
        private Double inputPpm;
        /** 비교 연산자 (>=, > 등) */
        private String operator;
        /** 임계 기준 함량 (%) */
        private Double thresholdPercent;
        /** 임계 기준 함량 (ppm) */
        private Double thresholdPpm;
        /** 주의사항 유형 (MANDATORY_WARNING, ALLERGEN_LABEL, USAGE_LIMIT) */
        private String precautionType; // MANDATORY_WARNING, ALLERGEN_LABEL, USAGE_LIMIT
        /** 주의사항 제목 */
        private String precautionTitle;
        /** 필수 표기 주의사항 문구 */
        private String precautionContent;
        /** 근거 법령/고시 출처 */
        private String regulationSource;
    }

    /**
     * [기능 정의] 마스터 DB 동기화 성분 규제 요약 항목 DTO
     * [사용 위치] EvaluateResponse.ingredientUpdates 리스트 요소
     * [주의사항] 국내(KR) 규제 상태 및 배합 한도 정보 포함
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class IngredientUpdateItem {
        /** 입력 국문 성분명 */
        private String inputKorName;
        /** 입력 영문 성분명 */
        private String inputEngName;
        /** 입력 INCI 성분명 */
        private String inputInciName;
        /** 매칭된 국문 성분명 */
        private String matchedKoreanName;
        /** 매칭된 INCI 성분명 */
        private String matchedInciName;
        /** CAS 번호 */
        private String casNumber;
        /** 국내 규제 상태 */
        private String krStatus;
        /** 국내 최대 배합 한도 (%) */
        private Double krLimit;
        /** 규제 등급 분류 */
        private String limitClass;
        /** 비고 */
        private String remarks;
    }

    /**
     * [기능 정의] 주의사항 판정 종합 결과 응답 DTO
     * [사용 위치] IngredientPrecautionDto 응답 페이로드
     * [주의사항] hasMandatoryWarnings가 true이면 라벨 표기 필수 경고 존재
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class EvaluateResponse {
        /** 입력된 전체 성분 수 */
        private int totalIngredients;
        /** 매칭된 주의사항 규칙 수 */
        private int matchedPrecautionCount;
        /** 법정 필수 경고 문구 포함 여부 */
        private boolean hasMandatoryWarnings;
        /** 매칭된 주의사항 문구 목록 */
        private List<PrecautionItem> precautions;
        /** 성분별 규제 상태 업데이트 목록 */
        private List<IngredientUpdateItem> ingredientUpdates;
    }
}
