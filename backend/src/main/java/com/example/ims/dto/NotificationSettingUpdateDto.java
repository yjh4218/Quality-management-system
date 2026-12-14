package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Builder;

/**
 * [기능 정의] 관리자 알림 발송 규칙(대상 역할·도메인·액션) 수정 요청 DTO
 * [사용 위치] NotificationController (/api/notifications/settings/{id}) 및 알림 설정 관리 화면
 * [주의사항] targetRoles는 콤마 구분 역할 문자열, 미지의 JSON 필드는 무시됨
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record NotificationSettingUpdateDto(
    /** 알림 설정 표시명 */
    String displayName,
    /** 알림 설정 설명 */
    String description,
    /** 수신 대상 역할 목록 문자열 */
    String targetRoles,
    /** 발생 도메인 구분 */
    String sourceDomain,
    /** 발생 액션 구분 */
    String sourceAction
) {}
