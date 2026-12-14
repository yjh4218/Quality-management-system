package com.example.ims.dto.dynamic;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * [기능 정의] 동적 화면(그리드·검색필드·메뉴 배치 포함) 신규 생성 요청 DTO
 * [사용 위치] DynamicScreenController (POST /api/dynamic/screens) 및 화면·메뉴 관리 빌더
 * [주의사항] screenCode는 영문/숫자/밑줄(_)만 허용되며 columns 최소 1개 이상 필수
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScreenCreateRequest {

    /** 화면 고유 코드 (영문/숫자/밑줄만 허용, 최대 50자, 필수) */
    @NotBlank(message = "화면 코드는 필수입니다.")
    @Size(max = 50, message = "화면 코드는 최대 50자까지 가능합니다.")
    @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "화면 코드는 영문, 숫자, 밑줄(_)만 사용할 수 있습니다.")
    private String screenCode;

    /** 화면 표시 명칭 (최대 100자, 필수) */
    @NotBlank(message = "화면명은 필수입니다.")
    @Size(max = 100, message = "화면명은 최대 100자까지 가능합니다.")
    private String screenName;

    /** 화면 유형 (기본값: GRID) */
    @Builder.Default
    private String screenType = "GRID";

    /** 데이터 조회/저장용 백엔드 API 엔드포인트 */
    @Size(max = 200, message = "API 엔드포인트는 최대 200자까지 가능합니다.")
    private String apiEndpoint;

    /** 동적 데이터 저장 대상 테이블명 */
    @Size(max = 100, message = "대상 테이블명은 최대 100자까지 가능합니다.")
    private String targetTable;

    /** 화면 설명 */
    private String description;

    /** 그리드 행 선택 기능 활성화 여부 */
    @Builder.Default
    private Boolean enableRowSelection = false;

    /** 행 선택 모드 (SINGLE, MULTI) */
    @Builder.Default
    private String rowSelectionMode = "MULTI";

    // 메뉴 배치 정보
    /** 배치할 상위 메뉴 ID */
    private Long parentMenuId;
    /** 사이드바 메뉴 아이콘 */
    private String menuIcon;
    /** 메뉴 정렬 순서 */
    private Integer menuOrder;

    // 컬럼 목록 (최소 1개 이상 권장)
    /** 그리드 컬럼 정의 목록 (최소 1개 필수) */
    @Valid
    @NotEmpty(message = "그리드 컬럼을 최소 1개 이상 추가해야 합니다.")
    private List<GridColumnCreateDto> columns;

    // 검색 필드 카탈로그 ID 목록
    /** 연결할 검색 필터 카탈로그 ID 목록 */
    private List<Long> searchFieldCatalogIds;

    /**
     * [기능 정의] 동적 화면 생성 시 개별 그리드 컬럼 정의 DTO
     * [사용 위치] ScreenCreateRequest.columns 리스트 요소
     * [주의사항] fieldKey와 label은 최대 50자 제한
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class GridColumnCreateDto {

        @NotBlank(message = "컬럼 필드키(fieldKey)는 필수입니다.")
        @Size(max = 50, message = "필드키는 최대 50자까지 가능합니다.")
        private String fieldKey;

        @NotBlank(message = "컬럼 표시명(label)은 필수입니다.")
        @Size(max = 50, message = "표시명은 최대 50자까지 가능합니다.")
        private String label;

        @NotBlank(message = "필드 타입은 필수입니다.")
        @Builder.Default
        private String fieldType = "TEXT";

        private Long relationSourceId;

        @Builder.Default
        private Integer width = 150;

        @Builder.Default
        private Boolean sortable = true;

        @Builder.Default
        private Boolean editable = false;

        @Builder.Default
        private Integer displayOrder = 0;

        @Builder.Default
        private Boolean isMeasure = false;

        @Builder.Default
        private Boolean isDimension = false;

        private String aggregationType;

        @Builder.Default
        private Boolean isPrimaryDate = false;

        @Builder.Default
        private Boolean isExcludedFromDashboard = false;
    }
}
