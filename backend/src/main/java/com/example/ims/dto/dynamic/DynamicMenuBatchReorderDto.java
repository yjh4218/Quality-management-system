package com.example.ims.dto.dynamic;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 사이드바 동적 메뉴 트리 순서 및 상위 메뉴 일괄 변경 요청 DTO
 * [사용 위치] DynamicMenuController (/api/dynamic/menus/reorder) 및 화면·메뉴 관리 화면
 * [주의사항] 최상위 루트 메뉴인 경우 parentId는 null 전달
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicMenuBatchReorderDto {
    /** 대상 메뉴 ID */
    private Long id;
    /** 이동할 상위 부모 메뉴 ID (최상위 메뉴면 null) */
    private Long parentId;
    /** 정렬 순서 */
    private Integer menuOrder;
}
