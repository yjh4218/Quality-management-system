package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

/**
 * [기능 정의] CAPA 최종 종결(Close) 승인 요청 DTO
 * [사용 위치] CapaController 및 CAPA 종결 처리 모달
 * [주의사항] closureComment는 필수 입력이며 종결 후 이력 변경 불가
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CapaCloseRequest {

    /** 최종 종결 검토 의견 (필수) */
    @NotBlank(message = "최종 종결 검토 의견은 필수입니다.")
    private String closureComment;
}
