package com.example.ims.dto.dynamic;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 동적/시스템 화면과 사이드바 메뉴 매핑 정보 조회 응답 DTO
 * [사용 위치] DynamicScreenController (/api/dynamic/screens/mappings) 및 화면·메뉴 관리 화면
 * [주의사항] isDynamic 플래그로 정적 하드코딩 화면과 동적 빌더 화면을 구분
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScreenMenuMappingResponse {
    /** 화면 ID */
    private Long screenId;
    /** 화면 고유 코드 */
    private String screenCode;
    /** 화면 표시 명칭 */
    private String screenName;
    /** 화면 유형 (GRID, DASHBOARD 등) */
    private String screenType;
    /** 화면 설명 */
    private String description;
    /** 연결된 메뉴 ID */
    private Long menuId;
    /** 메뉴 표시 명칭 */
    private String menuName;
    /** 메뉴 고유 코드 */
    private String menuCode;
    /** 상위 부모 메뉴 ID */
    private Long parentMenuId;
    /** 상위 부모 메뉴명 */
    private String parentMenuName;
    /** 메뉴 아이콘 키 */
    private String icon;
    /** 메뉴 정렬 순서 */
    private Integer menuOrder;
    /** 메뉴 활성 여부 */
    private Boolean isActive;
    /** 생성 일시 문자열 */
    private String createdAt;
    /** 동적 빌더 생성 화면 여부 */
    private Boolean isDynamic;
}
