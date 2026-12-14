package com.example.ims.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

/**
 * [기능 정의] 신제품 생산감리(또는 품목) 외부 공개 여부 변경 요청 DTO
 * [사용 위치] ProductionAuditController 및 생산감리 공개 여부 토글 UI
 * [주의사항] isDisclosed는 필수 입력이며 미지의 JSON 필드는 무시됨
 */
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductDisclosureUpdateDto(
    /** 외부 공개 여부 (필수) */
    @NotNull(message = "공개 여부(isDisclosed)는 필수 입력 항목입니다.")
    Boolean isDisclosed
) {}
