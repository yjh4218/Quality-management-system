package com.example.ims.dto.dynamic;

import com.example.ims.entity.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * [기능 정의] 동적 화면 렌더링에 필요한 전체 메타데이터 통합 응답 DTO
 * [사용 위치] DynamicScreenController (/api/dynamic/screens/{code}/meta) 및 DynamicScreenRenderer.jsx
 * [주의사항] 화면 기본정보, 검색필드, 그리드 컬럼, 사용자 개인화 뷰, 서브페이지 폼 및 연결 메뉴를 일괄 제공
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicScreenMetaResponse {
    /** 동적 화면 마스터 정보 */
    private DynamicScreen screen;
    /** 상단 검색 필터 필드 목록 */
    private List<SearchFieldDto> searchFields;
    /** AG-Grid 컬럼 정의 목록 */
    private List<GridColumnDto> gridColumns;
    /** 현재 사용자의 컬럼 표시/순서 개인화 설정 */
    private List<UserViewDto> userViews;
    /** 등록/수정 모달 서브페이지 정의 */
    private SubPageDto subPage;
    /** 연결된 사이드바 메뉴 정보 */
    private LinkedMenuDto menu;

    /**
     * [기능 정의] 동적 화면에 연결된 사이드바 메뉴 요약 DTO
     * [사용 위치] DynamicScreenMetaResponse.menu
     * [주의사항] 화면 상단 브레드크럼 및 메뉴 연동 정보 표시에 사용
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class LinkedMenuDto {
        private Long id;
        private String menuName;
        private String menuCode;
        private Long parentId;
        private String icon;
        private Integer menuOrder;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SearchFieldDto {
        private Long id;
        private Long catalogId;
        private String catalogKey;
        private String label;
        private String fieldType;
        private String componentKey;
        private Integer displayOrder;
        private MasterDataSource relationSource;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class GridColumnDto {
        private Long id;
        private String fieldKey;
        private String label;
        private String fieldType;
        private Integer width;
        private Boolean sortable;
        private Boolean editable;
        private Integer displayOrder;
        private Boolean isMeasure;
        private Boolean isDimension;
        private String aggregationType;
        private Boolean isPrimaryDate;
        private Boolean isExcludedFromDashboard;
        private MasterDataSource relationSource;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UserViewDto {
        private Long columnId;
        private String fieldKey;
        private Boolean isVisible;
        private Integer columnOrder;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SubPageDto {
        private Long id;
        private String pageType;
        private String buttonLabel;
        private List<FormFieldDto> formFields;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FormFormFieldDto {
        private Long id;
        private String fieldKey;
        private String label;
        private String fieldType;
        private Boolean isRequired;
        private Integer displayOrder;
        private Integer maxFileCount;
        private String acceptedFileTypes;
        private MasterDataSource relationSource;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FormFieldDto {
        private Long id;
        private String fieldKey;
        private String label;
        private String fieldType;
        private Boolean isRequired;
        private Integer displayOrder;
        private Integer maxFileCount;
        private String acceptedFileTypes;
        private MasterDataSource relationSource;
    }
}
