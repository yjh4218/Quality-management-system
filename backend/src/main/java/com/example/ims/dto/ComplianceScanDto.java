package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.List;

/**
 * [기능 정의] 전성분 글로벌 규제(한국/유럽/중국/미국/일본) 일괄 스캔 요청·응답 컨테이너 DTO
 * [사용 위치] IngredientComplianceController (/api/ingredients/compliance/scan) 및 성분 규제 검토 화면
 * [주의사항] Request/Response/ResultItem 정적 내부 클래스로 요청과 결과를 구조화
 */
public class ComplianceScanDto {

    /**
     * [기능 정의] 성분 규제 일괄 스캔 요청 DTO
     * [사용 위치] ComplianceScanDto 내부 요청 페이로드
     * [주의사항] countries 미지정 시 기본 국가 목록 적용 가능
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Request {
        /** 콤마/줄바꿈 등으로 구분된 전성분 원문 텍스트 */
        private String ingredientsText;
        /** 검토 대상 국가 코드 목록 (예: ["KR", "EU", "CN", "US", "JP"]) */
        private List<String> countries; // e.g. ["KR", "EU", "CN", "US", "JP"]
        /** 제품 사용 유형 (예: "LEAVE_ON", "RINSE_OFF") */
        private String productType; // e.g. "LEAVE_ON", "RINSE_OFF"
    }

    /**
     * [기능 정의] 성분 규제 스캔 종합 결과 응답 DTO
     * [사용 위치] ComplianceScanDto 내부 응답 페이로드
     * [주의사항] compliant가 false이면 1건 이상의 금지/제한 성분 포함
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Response {
        /** 전체 성분 규제 적합 여부 */
        private boolean compliant;
        /** 성분별·국가별 상세 판정 결과 목록 */
        private List<ResultItem> items;
    }

    /**
     * [기능 정의] 개별 성분 매칭 및 국가별 규제 판정 결과 항목 DTO
     * [사용 위치] ComplianceScanDto.Response.items 리스트 요소
     * [주의사항] limitPercentage는 배합 한도(%) 단위
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ResultItem {
        /** 입력된 원본 성분명 */
        private String inputName;
        /** 매칭된 국문 성분명 */
        private String matchedKoreanName;
        /** 매칭된 INCI 영문 성분명 */
        private String matchedInciName;
        /** 매칭된 CAS 번호 */
        private String casNumber;
        /** 판정 상태 (SAFE, WARNING, CRITICAL) */
        private String status; // SAFE, WARNING, CRITICAL (PROHIBITED)
        /** 해당 국가 코드 */
        private String country;
        /** 규제 유형 (PROHIBITED, RESTRICTED 등) */
        private String restrictionType; // PROHIBITED, RESTRICTED, etc.
        /** 최대 허용 배합 한도 (%) */
        private Double limitPercentage;
        /** 세부 사용 조건 및 주의사항 */
        private String conditionText;
    }
}
