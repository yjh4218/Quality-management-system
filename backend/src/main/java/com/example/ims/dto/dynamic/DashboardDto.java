package com.example.ims.dto.dynamic;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * [기능 정의] 동적 대시보드 레이아웃 및 위젯 배치 정보 요청·응답 DTO
 * [사용 위치] DynamicDashboardController (/api/dynamic/dashboards) 및 대시보드 빌더 화면
 * [주의사항] widgets 리스트에 그리드 좌표(positionX/Y) 및 크기(width/height) 포함
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DashboardDto {
    /** 대시보드 ID */
    private Long id;
    /** 데이터 소스 동적 화면 ID */
    private Long sourceScreenId;
    /** 대시보드 명칭 */
    private String dashboardName;
    /** 생성자 사용자 ID */
    private Long createdBy;
    /** 생성 일시 */
    private LocalDateTime createdAt;
    /** 대시보드에 배치된 위젯 목록 */
    private List<WidgetDto> widgets;

    /**
     * [기능 정의] 동적 대시보드 개별 위젯 배치 및 바인딩 정보 DTO
     * [사용 위치] DashboardDto.widgets 리스트 요소
     * [주의사항] boundFieldKey/secondaryFieldKey는 DynamicScreen 컬럼 fieldKey와 매핑
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class WidgetDto {
        /** 위젯 ID */
        private Long id;
        /** 위젯 유형 (KPI_CARD, BAR_CHART, PIE_CHART 등) */
        private String widgetType;
        /** 프론트엔드 렌더링 컴포넌트 키 */
        private String componentKey;
        /** 디자인 토큰(색상/테마) */
        private String designToken;
        /** 주 바인딩 데이터 필드 키 */
        private String boundFieldKey;
        /** 보조(그룹/차원) 바인딩 필드 키 */
        private String secondaryFieldKey;
        /** 위젯 표시 제목 */
        private String title;
        /** 그리드 X 좌표 */
        private Integer positionX;
        /** 그리드 Y 좌표 */
        private Integer positionY;
        /** 위젯 너비 (그리드 단위) */
        private Integer width;
        /** 위젯 높이 (그리드 단위) */
        private Integer height;
    }
}
