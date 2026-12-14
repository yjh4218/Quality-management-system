package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

/**
 * [기능 정의] 버그 리포트 처리 상태 변경 요청 DTO
 * [사용 위치] BugReportController (PATCH /api/bug-reports/{id}/status) 및 버그 리포트 관리 화면
 * [주의사항] status는 필수 입력이며 미지의 JSON 필드는 무시됨
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record BugReportStatusUpdateDto(
    /** 변경할 처리 상태값 (OPEN, IN_PROGRESS, RESOLVED, CLOSED 등, 필수) */
    @NotBlank(message = "변경할 상태값은 필수 입력 항목입니다.")
    String status
) {}
