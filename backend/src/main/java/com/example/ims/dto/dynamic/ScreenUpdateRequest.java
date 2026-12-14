package com.example.ims.dto.dynamic;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * [기능 정의] 동적 화면 구성(화면명·그리드 컬럼·검색필드·메뉴 배치) 수정 요청 DTO
 * [사용 위치] DynamicScreenController (PUT /api/dynamic/screens/{id}) 및 화면·메뉴 관리 화면
 * [주의사항] columns는 최소 1개 이상 필수이며 screenName은 최대 100자 제한
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScreenUpdateRequest {

    /** 화면 표시 명칭 (최대 100자, 필수) */
    @NotBlank(message = "화면명은 필수입니다.")
    @Size(max = 100, message = "화면명은 최대 100자까지 가능합니다.")
    private String screenName;

    /** 화면 유형 (기본값: GRID) */
    @Builder.Default
    private String screenType = "GRID";

    /** 화면 설명 */
    private String description;

    /** 백엔드 데이터 API 엔드포인트 */
    private String apiEndpoint;

    /** 그리드 행 선택 활성화 여부 */
    @Builder.Default
    private Boolean enableRowSelection = false;

    /** 행 선택 모드 (SINGLE, MULTI) */
    @Builder.Default
    private String rowSelectionMode = "MULTI";

    // 메뉴 배치 정보
    /** 상위 부모 메뉴 ID */
    private Long parentMenuId;
    /** 사이드바 메뉴 아이콘 */
    private String menuIcon;
    /** 메뉴 정렬 순서 */
    private Integer menuOrder;

    // 컬럼 목록 (최소 1개 이상)
    /** 수정할 그리드 컬럼 정의 목록 (최소 1개 필수) */
    @Valid
    @NotEmpty(message = "그리드 컬럼을 최소 1개 이상 추가해야 합니다.")
    private List<ScreenCreateRequest.GridColumnCreateDto> columns;

    // 검색 필드 카탈로그 ID 목록
    /** 연결할 검색 필터 카탈로그 ID 목록 */
    private List<Long> searchFieldCatalogIds;
}
