package com.example.ims.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * [기능 정의] 이벤트 유형별 알림 수신 채널 규칙 DTO
 * [사용 위치] NotificationController (/api/notifications/rules) 및 알림 설정 화면
 * [주의사항] channel(IN_APP, EMAIL 등)별 활성 여부(isActive) 제어
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationRuleDto {
    /** 규칙 ID */
    private Long id;
    /** 알림 이벤트 유형 */
    private String eventType;
    /** 알림 발송 채널 (IN_APP, EMAIL 등) */
    private String channel;
    /** 활성화 여부 */
    private Boolean isActive;
}
