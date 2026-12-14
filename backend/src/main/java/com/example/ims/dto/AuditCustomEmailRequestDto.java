package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import lombok.Builder;

/**
 * [기능 정의] 신제품 생산감리 커스텀 이메일 발송 요청 DTO
 * [사용 위치] ProductionAuditController 및 생산감리 알림 메일 미리보기 모달
 * [주의사항] toEmail, subject, body 모두 필수 입력이며 미지의 JSON 필드는 무시됨
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record AuditCustomEmailRequestDto(
    /** 수신자 이메일 주소 (필수) */
    @NotBlank(message = "수신자 이메일 주소는 필수입니다.")
    String toEmail,

    /** 이메일 제목 (필수) */
    @NotBlank(message = "메일 제목은 필수입니다.")
    String subject,

    /** 이메일 본문 내용 (필수) */
    @NotBlank(message = "메일 본문 내용은 필수입니다.")
    String body
) {}
