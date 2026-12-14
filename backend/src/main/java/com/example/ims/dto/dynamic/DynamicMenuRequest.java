package com.example.ims.dto.dynamic;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 동적 사이드바 메뉴 생성 및 수정 요청 DTO
 * [사용 위치] DynamicMenuController (/api/dynamic/menus) 및 화면·메뉴 관리 모달
 * [주의사항] menuCode는 고유 키이며 screenId로 동적 화면 또는 시스템 화면과 연결
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicMenuRequest {
    /** 메뉴 표시 명칭 */
    private String menuName;
    /** 메뉴 고유 코드 */
    private String menuCode;
    /** 상위 부모 메뉴 ID (최상위 그룹이면 null) */
    private Long parentId;
    /** 메뉴 아이콘 키 */
    private String icon;
    /** 동일 레벨 내 표시 순서 */
    private Integer menuOrder;
    /** 연결할 화면 ID */
    private Long screenId;
    /** 메뉴 유형 (GROUP, ITEM 등) */
    private String menuType;
    /** 메뉴 활성(노출) 여부 */
    private Boolean isActive;
}
