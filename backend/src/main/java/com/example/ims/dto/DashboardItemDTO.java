package com.example.ims.dto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.util.Map;

/**
 * [기능 정의] 시스템 대시보드 카드용 경량 아이템 응답 DTO
 * [사용 위치] DashboardDTO 하위 각 위젯 리스트 및 메인 대시보드 카드
 * [주의사항] 전체 엔티티 직렬화 오버헤드를 줄이기 위해 핵심 식별/상태 필드만 전송
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardItemDTO {
    /** 대상 레코드 ID */
    private Long id;
    /** 식별 코드 (itemCode, username, grnNumber 등) */
    private String code;     // itemCode or username or grnNumber
    /** 표시 명칭 (productName, 성명, 설명 등) */
    private String name;     // productName or real name or description
    /** 상태값 (dimensionsStatus, overallStatus, action 등) */
    private String status;   // dimensionsStatus or overallStatus or action
    /** 기준 일시 문자열 (createdAt, modifiedAt, inboundDate 등) */
    private String date;     // createdAt or modifiedAt or inboundDate
    /** 분류/소속 (manufacturer, company, entityType 등) */
    private String category; // manufacturer or company or entityType
    /** 위젯별 추가 부가 정보 맵 */
    private Map<String, Object> extraInfo; // Optional extra fields
}
