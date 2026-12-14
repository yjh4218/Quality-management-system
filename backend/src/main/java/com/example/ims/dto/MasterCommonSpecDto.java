package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * [기능 정의] 마스터 품목과 채널별 파생 품목 간 공통 스펙(전성분·단상자 규격) 비교·동기화 DTO
 * [사용 위치] MasterCommonSpecController (/api/master-common-spec) 및 마스터 공통 스펙 비교 화면
 * [주의사항] 단상자 치수(boxWidth/Length/Height)는 mm 단위 사용
 */
public class MasterCommonSpecDto {

    /**
     * [기능 정의] 마스터 품목에서 파생된 채널별 품목의 스펙 및 불일치(Drift) 여부 DTO
     * [사용 위치] MasterCommonSpecGroupDto.derivedItems 리스트 요소
     * [주의사항] hasDrift가 true이면 전성분 또는 박스 규격 불일치 존재
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DerivedProductSpecDto {
        /** 파생 품목 ID */
        private Long id;
        /** 파생 품목 코드 */
        private String itemCode;
        /** 파생 품목명 */
        private String productName;
        /** 판매 채널 목록 */
        private List<String> channels;
        /** 파생 품목 전성분 */
        private String ingredients;
        /** 단상자 가로 (mm) */
        private Double boxWidth;
        /** 단상자 세로 (mm) */
        private Double boxLength;
        /** 단상자 높이 (mm) */
        private Double boxHeight;
        /** 단상자 통합 규격 문자열 */
        private String boxSpec;
        /** 마스터 대비 전성분 불일치 여부 */
        private boolean ingredientMismatch;
        /** 마스터 대비 단상자 규격 불일치 여부 */
        private boolean boxSpecMismatch;
        /** 전체 스펙 불일치(Drift) 발생 여부 */
        private boolean hasDrift;
    }

    /**
     * [기능 정의] 마스터 품목 기준 파생 품목 그룹 및 불일치 집계 DTO
     * [사용 위치] MasterCommonSpecSplitView 조회 응답 목록
     * [주의사항] totalDriftCount로 마스터 대비 불일치 건수 요약 제공
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MasterCommonSpecGroupDto {
        /** 마스터 품목 ID */
        private Long masterProductId;
        /** 마스터 품목 코드 */
        private String masterItemCode;
        /** 마스터 품목명 */
        private String masterProductName;
        /** 브랜드명 */
        private String brandName;
        /** 제조사명 */
        private String manufacturerName;
        /** 마스터 기준 전성분 */
        private String masterIngredients;
        /** 마스터 단상자 가로 (mm) */
        private Double masterBoxWidth;
        /** 마스터 단상자 세로 (mm) */
        private Double masterBoxLength;
        /** 마스터 단상자 높이 (mm) */
        private Double masterBoxHeight;
        /** 마스터 단상자 통합 규격 문자열 */
        private String masterBoxSpec;
        /** 연결된 파생 품목 수 */
        private int derivedCount;
        /** 파생 품목들이 속한 전체 채널 목록 */
        private List<String> channelList;
        /** 전성분 불일치 파생 품목 수 */
        private int ingredientDriftCount;
        /** 단상자 규격 불일치 파생 품목 수 */
        private int boxSpecDriftCount;
        /** 총 불일치 파생 품목 수 */
        private int totalDriftCount;
        /** 파생 품목 상세 비교 목록 */
        private List<DerivedProductSpecDto> derivedItems;
    }

    /**
     * [기능 정의] 마스터 품목 공통 스펙을 선택된 파생 품목들로 일괄 동기화 요청 DTO
     * [사용 위치] MasterCommonSpecController (POST /api/master-common-spec/sync)
     * [주의사항] syncIngredients, syncBoxSpec 플래그로 동기화 대상 항목 선택
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MasterSpecSyncRequest {
        /** 기준 마스터 품목 ID */
        private Long masterProductId;
        /** 동기화 대상 파생 품목 ID 목록 */
        private List<Long> targetProductIds;
        /** 전성분 동기화 여부 (기본값: true) */
        private boolean syncIngredients = true;
        /** 단상자 규격 동기화 여부 (기본값: true) */
        private boolean syncBoxSpec = true;
    }
}
