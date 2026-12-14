package com.example.ims.dto.dynamic;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * [기능 정의] 동적 화면 사용자별 그리드 컬럼 표시 여부 및 순서 개인화 저장 요청 DTO
 * [사용 위치] DynamicScreenController (/api/dynamic/screens/{id}/user-view) 및 DynamicGrid.jsx
 * [주의사항] settings 목록에 변경된 컬럼별 columnId, isVisible, columnOrder 전달
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserViewUpdateRequest {
    /** 사용자 개인화 컬럼 설정 목록 */
    private List<ColumnViewSetting> settings;

    /**
     * [기능 정의] 개별 그리드 컬럼의 사용자별 표시/순서 설정 항목 DTO
     * [사용 위치] UserViewUpdateRequest.settings 리스트 요소
     * [주의사항] columnId는 ScreenGridColumn ID 참조
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ColumnViewSetting {
        /** 그리드 컬럼 ID */
        private Long columnId;
        /** 컬럼 화면 노출 여부 */
        private Boolean isVisible;
        /** 사용자 지정 컬럼 정렬 순서 */
        private Integer columnOrder;
    }
}
