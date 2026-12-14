package com.example.ims.dto.dynamic;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * [기능 정의] 계층형 동적 사이드바 메뉴 트리 및 사용자별 액션 권한 응답 DTO
 * [사용 위치] DynamicMenuController (/api/dynamic/menus) 및 App.jsx 좌측 사이드바
 * [주의사항] canCreate/canEdit/canDelete는 로그인 사용자의 Role 권한 매트릭스에 따라 결정됨
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicMenuResponse {
    /** 메뉴 ID */
    private Long id;
    /** 상위 메뉴 ID */
    private Long parentId;
    /** 메뉴 표시 명칭 */
    private String menuName;
    /** 메뉴 고유 코드 */
    private String menuCode;
    /** 정렬 순서 */
    private Integer menuOrder;
    /** 연결 화면 ID */
    private Long screenId;
    /** 연결 화면 코드 */
    private String screenCode;
    /** 연결 화면 유형 */
    private String screenType;
    /** 동적 빌더 화면 여부 */
    private Boolean isDynamicScreen;
    /** 메뉴 유형 (GROUP, ITEM) */
    private String menuType;
    /** 시스템 기본 메뉴 여부 (삭제 보호 대상) */
    private Boolean isSystem;
    /** 생성 일시 문자열 */
    private String createdAt;
    /** 아이콘 키 */
    private String icon;
    /** 현재 사용자의 등록(Create) 권한 여부 */
    private Boolean canCreate;
    /** 현재 사용자의 수정(Edit) 권한 여부 */
    private Boolean canEdit;
    /** 현재 사용자의 삭제(Delete) 권한 여부 */
    private Boolean canDelete;

    /** 하위 자식 메뉴 목록 (재귀 트리 구조) */
    @Builder.Default
    private List<DynamicMenuResponse> children = new ArrayList<>();
}
