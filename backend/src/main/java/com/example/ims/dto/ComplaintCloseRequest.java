package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

/**
 * [기능 정의] 고객 불만·안전성 평가 최종 종결(Close) 요청 DTO
 * [사용 위치] ComplaintSafetyController 및 불만 안전성 평가 종결 모달
 * [주의사항] closedBy 및 closureRemarks 모두 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ComplaintCloseRequest {

    /** 종결 승인자 성명 (필수) */
    @NotBlank(message = "종결 승인자 성명은 필수입니다.")
    private String closedBy;

    /** 종결 종합 소견 (필수) */
    @NotBlank(message = "종결 종합 소견은 필수입니다.")
    private String closureRemarks;
}
