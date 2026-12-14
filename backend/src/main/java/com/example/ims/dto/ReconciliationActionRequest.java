package com.example.ims.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

/**
 * [기능 정의] 외부 연계 데이터 불일치 수기 대사(Reconciliation) 검토 승인 요청 DTO
 * [사용 위치] TraceabilityController 및 외부 연계 대사 모달
 * [주의사항] reconciliationNotes(대사 검토 의견)는 필수 입력 항목
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReconciliationActionRequest {

    /** 수기 대사 검토 의견 (필수) */
    @NotBlank(message = "대사 검토 의견은 필수입니다.")
    private String reconciliationNotes;
}
