package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

/**
 * [기능 정의] NCR(부적합품 보고서) 최종 종결(Close) 요청 DTO
 * [사용 위치] NonConformanceController 및 NCR 종결 처리 모달
 * [주의사항] closureRemarks(종결 검토 및 확인 의견)는 필수 입력
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NcrCloseRequest {

    /** 종결 검토 및 확인 의견 (필수) */
    @NotBlank(message = "종결 검토 및 확인 의견은 필수입니다.")
    private String closureRemarks;
}
